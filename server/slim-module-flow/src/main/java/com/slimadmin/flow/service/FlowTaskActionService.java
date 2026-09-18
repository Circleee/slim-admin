package com.slimadmin.flow.service;

import cn.dev33.satoken.stp.StpUtil;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.flow.domain.FaFlowDefExtEntity;
import com.slimadmin.flow.domain.FaFlowInstanceExtEntity;
import com.slimadmin.flow.engine.FaApproverResolver;
import com.slimadmin.flow.engine.FaFlowExtHelper;
import com.slimadmin.flow.engine.FaFlowNotifier;
import com.slimadmin.flow.mapper.FaFlowInstanceExtMapper;
import com.slimadmin.flow.model.FlowTreeModels.NodeExtConfig;
import com.slimadmin.flow.service.FaFlowRuntimeService.FlowActionRequest;
import com.slimadmin.flow.service.FaFlowRuntimeService.InstanceDetailView;
import com.slimadmin.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.dromara.warm.flow.core.dto.FlowParams;
import org.dromara.warm.flow.core.entity.HisTask;
import org.dromara.warm.flow.core.entity.Instance;
import org.dromara.warm.flow.core.entity.Node;
import org.dromara.warm.flow.core.entity.Task;
import org.dromara.warm.flow.core.enums.NodeType;
import org.dromara.warm.flow.core.enums.SkipType;
import org.dromara.warm.flow.core.enums.UserType;
import org.dromara.warm.flow.core.service.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 流程审批办理、撤回、撤销及管理员干预服务
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Service
@RequiredArgsConstructor
public class FlowTaskActionService {

    private final InsService insService;
    private final TaskService taskService;
    private final HisTaskService hisTaskService;
    private final UserService flowUserService;
    private final NodeService nodeService;
    private final FaFlowInstanceExtMapper instanceExtMapper;
    private final SysUserMapper sysUserMapper;
    private final FaFlowExtHelper extHelper;
    private final FaApproverResolver approverResolver;
    private final FaFlowNotifier notifier;
    private final FlowRuntimeSupport support;
    private final FlowQueryService queryService;

    @Transactional(rollbackFor = Exception.class)
    public InstanceDetailView executeAction(FlowActionRequest req) {
        if (req.taskId() == null) throw new BusinessException(400, "任务 ID 不能为空");
        Task task = taskService.getById(req.taskId());
        if (task == null) throw new BusinessException(404, "待办任务不存在或已被处理");

        String userId = StpUtil.getLoginIdAsString();
        SysUserEntity operator = sysUserMapper.selectById(userId);
        String operatorName = operator != null ? support.safe(operator.getRealName(), operator.getUsername()) : userId;
        String operatorOrgId = operator != null ? support.safe(operator.getOrgId()) : "";

        List<String> taskAssignees = support.getTaskAssigneeIds(task.getId());
        if (!taskAssignees.contains(userId)) {
            throw new BusinessException(403, "您不是当前审批任务的待办处理人，无权执行此操作");
        }

        FaFlowInstanceExtEntity insExt = support.getInsExt(task.getInstanceId());
        if (insExt == null) throw new BusinessException(404, "流程实例扩展信息不存在");
        FaFlowDefExtEntity defExt = extHelper.getByDefId(insExt.getDefId());
        Map<String, NodeExtConfig> nodeExtMap = extHelper.parseNodeExtMap(defExt);
        NodeExtConfig curNodeExt = nodeExtMap.get(task.getNodeCode());

        String action = support.safe(req.action()).toUpperCase(Locale.ROOT);
        checkButtonEnabled(curNodeExt, action);

        Instance wfIns = insService.getById(task.getInstanceId());
        Map<String, Object> vars = new LinkedHashMap<>(extHelper.parseJsonMap(wfIns == null ? null : wfIns.getVariable()));
        if (req.variables() != null) vars.putAll(req.variables());
        vars.put(FaFlowExtHelper.VAR_DEF_ID, insExt.getDefId());
        vars.put(FaFlowExtHelper.VAR_STARTER_ID, insExt.getStarterId());
        vars.put(FaFlowExtHelper.VAR_STARTER_ORG_ID, insExt.getStarterOrgId());
        vars.put(FaFlowExtHelper.VAR_PREV_ORG_ID, operatorOrgId);
        if (req.selectedNextAssignees() != null && !req.selectedNextAssignees().isEmpty()) {
            vars.put(FaFlowExtHelper.VAR_SELECTED_PREFIX + "next", req.selectedNextAssignees());
        }

        String comment = support.safe(req.comment());
        FlowParams params = FlowParams.build()
                .handler(userId)
                .permissionFlag(List.of(userId))
                .message(comment)
                .variable(vars);

        switch (action) {
            case "AGREE" -> {
                params.skipType(SkipType.PASS.getKey());
                if (req.selectedNextAssignees() != null && !req.selectedNextAssignees().isEmpty()) {
                    params.nextHandler(req.selectedNextAssignees().toArray(new String[0]));
                }
                taskService.skip(task.getId(), params);
            }
            case "RETURN" -> {
                params.skipType(SkipType.REJECT.getKey());
                if (req.targetNodeCode() != null && !req.targetNodeCode().isBlank()) {
                    params.nodeCode(req.targetNodeCode().trim());
                    taskService.skip(task.getId(), params);
                } else {
                    taskService.rejectLast(task.getId(), params);
                }
                notifier.publishEvent(insExt, userId, operatorName, task.getNodeCode(), task.getNodeName(), "RETURNED", comment, vars);
            }
            case "REJECT_END" -> {
                taskService.termination(task.getId(), params);
                insExt.setBizStatus("REJECTED");
                insExt.setEndTime(LocalDateTime.now());
                instanceExtMapper.updateById(insExt);
                notifier.notifyInboxAfterCommit(List.of(insExt.getStarterId()),
                        "审批已拒绝：" + insExt.getTitle(),
                        operatorName + " 拒绝并终止了您的申请「" + insExt.getTitle() + "」，审批意见：" + support.nonBlank(comment, "无"));
                notifier.publishEvent(insExt, userId, operatorName, task.getNodeCode(), task.getNodeName(), "REJECTED", comment, vars);
                return queryService.getInstanceDetail(insExt.getInstanceId());
            }
            case "AGREE_END" -> {
                String endNodeCode = findEndNodeCode(insExt.getDefId());
                params.skipType(SkipType.PASS.getKey()).nodeCode(endNodeCode);
                taskService.skip(task.getId(), params);
            }
            case "TRANSFER" -> {
                List<String> targets = approverResolver.filterActiveUserIds(req.targetUserIds());
                if (targets.isEmpty()) throw new BusinessException(400, "请选择有效的转办目标人员");
                params.addHandlers(targets);
                taskService.transfer(task.getId(), params);
                notifier.notifyInboxAfterCommit(targets,
                        "收到转办待办：" + insExt.getTitle(),
                        operatorName + " 将审批任务「" + insExt.getTitle() + "」转办给您处理。");
                return queryService.getInstanceDetail(insExt.getInstanceId());
            }
            case "ADD_SIGN" -> {
                List<String> targets = approverResolver.filterActiveUserIds(req.targetUserIds());
                if (targets.isEmpty()) throw new BusinessException(400, "请选择有效的加签人员");
                params.addHandlers(targets);
                taskService.addSignature(task.getId(), params);
                notifier.notifyInboxAfterCommit(targets,
                        "收到加签待办：" + insExt.getTitle(),
                        operatorName + " 邀请您加签审批「" + insExt.getTitle() + "」。");
                return queryService.getInstanceDetail(insExt.getInstanceId());
            }
            case "SUB_SIGN" -> {
                if (req.targetUserIds() == null || req.targetUserIds().isEmpty()) {
                    throw new BusinessException(400, "请选择要减签的人员");
                }
                params.reductionHandlers(req.targetUserIds());
                taskService.reductionSignature(task.getId(), params);
                return queryService.getInstanceDetail(insExt.getInstanceId());
            }
            default -> throw new BusinessException(400, "不支持的审批动作：" + action);
        }

        List<Task> postTasks = taskService.getByInsId(insExt.getInstanceId());
        for (Task pt : postTasks) {
            if (NodeType.isStart(pt.getNodeType())) {
                List<String> existingUsers = support.getTaskAssigneeIds(pt.getId());
                if (existingUsers.isEmpty()) {
                    flowUserService.updatePermission(pt.getId(), List.of(insExt.getStarterId()),
                            UserType.APPROVAL.getKey(), false, userId);
                }
            }
        }

        support.advanceAutoNodes(insExt, defExt, vars, userId);
        support.syncFinalStatusAndNotify(insExt, userId, operatorName, action, comment, vars);
        return queryService.getInstanceDetail(insExt.getInstanceId());
    }

    @Transactional(rollbackFor = Exception.class)
    public InstanceDetailView withdraw(Long instanceId, String comment) {
        String userId = StpUtil.getLoginIdAsString();
        FaFlowInstanceExtEntity insExt = support.getInsExt(instanceId);
        if (insExt == null) throw new BusinessException(404, "流程实例不存在");
        if (!"RUNNING".equals(insExt.getBizStatus())) {
            throw new BusinessException(400, "当前流程已结束，无法撤回");
        }
        List<HisTask> hisList = hisTaskService.getByInsId(instanceId);
        if (hisList == null || hisList.isEmpty()) {
            throw new BusinessException(400, "暂无可撤回的历史审批节点");
        }
        hisList.sort(Comparator.comparing(HisTask::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder())).reversed());
        HisTask latest = hisList.get(0);
        if (!Objects.equals(latest.getApprover(), userId)) {
            throw new BusinessException(403, "仅上一环节办理人可在下一环节未审批前执行撤回");
        }

        FlowParams params = FlowParams.build()
                .handler(userId)
                .ignore(true)
                .message(support.nonBlank(comment, "主动撤回"));
        taskService.revoke(instanceId, params);

        List<Task> active = taskService.getByInsId(instanceId);
        for (Task t : active) {
            List<String> users = support.getTaskAssigneeIds(t.getId());
            if (!users.contains(userId)) {
                flowUserService.updatePermission(t.getId(), List.of(userId), UserType.APPROVAL.getKey(), false, userId);
            }
        }
        return queryService.getInstanceDetail(instanceId);
    }

    @Transactional(rollbackFor = Exception.class)
    public InstanceDetailView cancel(Long instanceId, String comment) {
        String userId = StpUtil.getLoginIdAsString();
        FaFlowInstanceExtEntity insExt = support.getInsExt(instanceId);
        if (insExt == null) throw new BusinessException(404, "流程实例不存在");
        if (!Objects.equals(insExt.getStarterId(), userId)) {
            throw new BusinessException(403, "仅流程发起人可以撤销申请");
        }
        if (!"RUNNING".equals(insExt.getBizStatus())) {
            throw new BusinessException(400, "当前流程状态不支持撤销");
        }
        List<HisTask> nonStartHis = support.safeHisTasks(instanceId).stream()
                .filter(h -> !NodeType.isStart(h.getNodeType()))
                .toList();
        if (!nonStartHis.isEmpty()) {
            throw new BusinessException(400, "已有审批人处理过该流程，无法撤销");
        }
        FlowParams params = FlowParams.build()
                .handler(userId)
                .ignore(true)
                .message(support.nonBlank(comment, "发起人主动撤销"));
        taskService.terminationByInsId(instanceId, params);
        insExt.setBizStatus("CANCELED");
        insExt.setEndTime(LocalDateTime.now());
        instanceExtMapper.updateById(insExt);
        notifier.publishEvent(insExt, userId, insExt.getStarterName(), "start", "发起申请", "CANCELED", comment, Map.of());
        return queryService.getInstanceDetail(instanceId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void adminReassignTask(Long taskId, List<String> newUserIds, String reason) {
        Task task = taskService.getById(taskId);
        if (task == null) throw new BusinessException(404, "活跃任务不存在");
        List<String> valid = approverResolver.filterActiveUserIds(newUserIds);
        if (valid.isEmpty()) throw new BusinessException(400, "请选择至少一位有效的审批人");
        String adminId = StpUtil.getLoginIdAsString();
        flowUserService.updatePermission(taskId, valid, UserType.APPROVAL.getKey(), true, adminId);
        FaFlowInstanceExtEntity insExt = support.getInsExt(task.getInstanceId());
        if (insExt != null) {
            notifier.notifyInboxAfterCommit(valid,
                    "管理员指派审批：" + insExt.getTitle(),
                    "管理员已将「" + insExt.getTitle() + "」当前节点（" + task.getNodeName() + "）调整由您处理。"
                            + (reason == null || reason.isBlank() ? "" : " 备注：" + reason));
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void adminTerminateInstance(Long instanceId, String reason) {
        FaFlowInstanceExtEntity insExt = support.getInsExt(instanceId);
        if (insExt == null) throw new BusinessException(404, "流程实例不存在");
        if (!"RUNNING".equals(insExt.getBizStatus())) {
            throw new BusinessException(400, "当前实例已结束，无需终止");
        }
        String adminId = StpUtil.getLoginIdAsString();
        FlowParams params = FlowParams.build()
                .handler(adminId)
                .ignore(true)
                .message(support.nonBlank(reason, "管理员强制终止"));
        taskService.terminationByInsId(instanceId, params);
        insExt.setBizStatus("TERMINATED");
        insExt.setEndTime(LocalDateTime.now());
        instanceExtMapper.updateById(insExt);
        notifier.notifyInboxAfterCommit(List.of(insExt.getStarterId()),
                "流程已被终止：" + insExt.getTitle(),
                "您的流程「" + insExt.getTitle() + "」已被管理员终止。原因：" + support.nonBlank(reason, "无"));
        notifier.publishEvent(insExt, adminId, "管理员", "", "", "TERMINATED", reason, Map.of());
    }

    private void checkButtonEnabled(NodeExtConfig nodeExt, String action) {
        if (nodeExt == null || nodeExt.getButtons() == null || nodeExt.getButtons().isEmpty()) return;
        if ("AGREE".equals(action) || "SUB_SIGN".equals(action)) return;
        boolean enabled = nodeExt.getButtons().stream()
                .anyMatch(b -> action.equalsIgnoreCase(b.getCode()) && Boolean.TRUE.equals(b.getVisible()));
        if (!enabled) {
            throw new BusinessException(400, "当前审批节点未启用「" + action + "」操作按钮");
        }
    }

    private String findEndNodeCode(Long defId) {
        List<Node> nodes = nodeService.getByDefId(defId);
        if (nodes != null) {
            for (Node n : nodes) {
                if (NodeType.isEnd(n.getNodeType())) return n.getNodeCode();
            }
        }
        return "end";
    }
}
