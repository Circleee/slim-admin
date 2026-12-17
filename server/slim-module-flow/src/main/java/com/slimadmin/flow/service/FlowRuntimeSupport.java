package com.slimadmin.flow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.flow.domain.SlimFlowCcEntity;
import com.slimadmin.flow.domain.SlimFlowDefExtEntity;
import com.slimadmin.flow.domain.SlimFlowInstanceExtEntity;
import com.slimadmin.flow.engine.SlimApproverResolver;
import com.slimadmin.flow.engine.SlimFlowExtHelper;
import com.slimadmin.flow.engine.SlimFlowNotifier;
import com.slimadmin.flow.mapper.SlimFlowCcMapper;
import com.slimadmin.flow.mapper.SlimFlowInstanceExtMapper;
import com.slimadmin.flow.model.FlowTreeModels.NodeExtConfig;
import com.slimadmin.flow.service.SlimFlowRuntimeService.CenterItem;
import com.slimadmin.flow.service.SlimFlowRuntimeService.UserBrief;
import com.slimadmin.framework.web.PageResult;
import lombok.RequiredArgsConstructor;
import org.dromara.warm.flow.core.dto.FlowParams;
import org.dromara.warm.flow.core.entity.HisTask;
import org.dromara.warm.flow.core.entity.Instance;
import org.dromara.warm.flow.core.entity.Task;
import org.dromara.warm.flow.core.enums.NodeType;
import org.dromara.warm.flow.core.enums.SkipType;
import org.dromara.warm.flow.core.enums.UserType;
import org.dromara.warm.flow.core.service.HisTaskService;
import org.dromara.warm.flow.core.service.InsService;
import org.dromara.warm.flow.core.service.TaskService;
import org.dromara.warm.flow.core.service.UserService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 流程运行态共享底层支持组件（自动推进抄送/空节点、办结状态同步、任务人员与分页格式化工具）
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Component
@RequiredArgsConstructor
public class FlowRuntimeSupport {

    public static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    public static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final InsService insService;
    private final TaskService taskService;
    private final HisTaskService hisTaskService;
    private final UserService flowUserService;
    private final SlimFlowInstanceExtMapper instanceExtMapper;
    private final SlimFlowCcMapper ccMapper;
    private final SlimFlowExtHelper extHelper;
    private final SlimApproverResolver approverResolver;
    private final SlimFlowNotifier notifier;

    public void advanceAutoNodes(SlimFlowInstanceExtEntity insExt, SlimFlowDefExtEntity defExt,
                                 Map<String, Object> vars, String lastOperatorId) {
        Map<String, NodeExtConfig> nodeExtMap = extHelper.parseNodeExtMap(defExt);
        for (int guard = 0; guard < 20; guard++) {
            List<Task> tasks = taskService.getByInsId(insExt.getInstanceId());
            if (tasks == null || tasks.isEmpty()) break;

            boolean progressed = false;
            for (Task t : tasks) {
                NodeExtConfig ne = nodeExtMap.get(t.getNodeCode());
                if (ne == null) continue;

                // 1) 自动抄送节点 CC
                if ("CC".equals(ne.getNodeKind())) {
                    List<String> ccUsers = approverResolver.resolveRules(ne.getCcRules(),
                            new SlimApproverResolver.ResolveContext(insExt.getStarterId(), insExt.getStarterOrgId(),
                                    safe(vars.get(SlimFlowExtHelper.VAR_PREV_ORG_ID)), vars, List.of()));
                    Map<String, SysUserEntity> uMap = approverResolver.loadUsersMap(ccUsers);
                    for (String uid : ccUsers) {
                        SlimFlowCcEntity cc = new SlimFlowCcEntity();
                        cc.setInstanceId(insExt.getInstanceId());
                        cc.setNodeCode(t.getNodeCode());
                        cc.setNodeName(nonBlank(t.getNodeName(), "抄送"));
                        cc.setUserId(uid);
                        SysUserEntity u = uMap.get(uid);
                        cc.setUserName(u != null ? safe(u.getRealName(), u.getUsername()) : uid);
                        cc.setIsRead(false);
                        cc.setCreateTime(LocalDateTime.now());
                        ccMapper.insert(cc);
                    }
                    if (Boolean.TRUE.equals(ne.getSendNotice()) && !ccUsers.isEmpty()) {
                        notifier.notifyInboxAfterCommit(ccUsers,
                                "收到审批抄送：" + insExt.getTitle(),
                                "流程「" + insExt.getTitle() + "」已抄送给您，请前往流程管理查看。");
                    }
                    FlowParams autoParams = FlowParams.build()
                            .handler("SYSTEM_CC")
                            .ignore(true)
                            .skipType(SkipType.PASS.getKey())
                            .message("自动抄送完成")
                            .variable(vars);
                    taskService.skip(t.getId(), autoParams);
                    progressed = true;
                    break;
                }

                // 2) 空审批人 AUTO_PASS 或与上一处理人相同自动跳过
                if ("APPROVE".equals(ne.getNodeKind())) {
                    List<String> assignees = getTaskAssigneeIds(t.getId());
                    boolean isAutoPass = assignees.contains("SYSTEM_AUTO_PASS");
                    boolean isSameSkip = Boolean.TRUE.equals(ne.getAutoSkipSameApprover())
                            && assignees.size() == 1 && assignees.get(0).equals(lastOperatorId);
                    if (isAutoPass || isSameSkip) {
                        FlowParams autoParams = FlowParams.build()
                                .handler(isAutoPass ? "SYSTEM_AUTO_PASS" : lastOperatorId)
                                .ignore(true)
                                .skipType(SkipType.PASS.getKey())
                                .message(isAutoPass ? "无匹配审批人自动通过" : "审批人与上一节点相同自动跳过")
                                .variable(vars);
                        taskService.skip(t.getId(), autoParams);
                        progressed = true;
                        break;
                    }
                }
            }
            if (!progressed) break;
        }
    }

    public void syncFinalStatusAndNotify(SlimFlowInstanceExtEntity insExt, String operatorId, String operatorName,
                                         String action, String comment, Map<String, Object> vars) {
        Instance wfIns = insService.getById(insExt.getInstanceId());
        List<Task> activeTasks = taskService.getByInsId(insExt.getInstanceId());

        if ((wfIns != null && NodeType.isEnd(wfIns.getNodeType())) || activeTasks.isEmpty()) {
            if ("RUNNING".equals(insExt.getBizStatus())) {
                insExt.setBizStatus("APPROVED");
                insExt.setEndTime(LocalDateTime.now());
                instanceExtMapper.updateById(insExt);
                notifier.notifyInboxAfterCommit(List.of(insExt.getStarterId()),
                        "审批已通过：" + insExt.getTitle(),
                        "您发起的申请「" + insExt.getTitle() + "」已全部审批通过并办结。");
                notifier.publishEvent(insExt, operatorId, operatorName, "end", "流程结束", "APPROVED", comment, vars);
            }
            return;
        }

        Set<String> nextAssignees = new LinkedHashSet<>();
        for (Task t : activeTasks) {
            nextAssignees.addAll(getTaskAssigneeIds(t.getId()));
        }
        notifier.notifyInboxAfterCommit(nextAssignees,
                "您有新的待审批事项：" + insExt.getTitle(),
                insExt.getStarterName() + " 发起的「" + insExt.getTitle() + "」当前已流转至您处理，请及时审批。");
        notifier.publishEvent(insExt, operatorId, operatorName,
                activeTasks.get(0).getNodeCode(), activeTasks.get(0).getNodeName(),
                "START".equals(action) ? "START" : "TASK_CREATED", comment, vars);
    }

    public List<String> getTaskAssigneeIds(Long taskId) {
        List<String> perms = flowUserService.getPermission(taskId, UserType.APPROVAL.getKey(),
                UserType.TRANSFER.getKey(), UserType.DEPUTE.getKey());
        return perms == null ? List.of() : perms;
    }

    public List<HisTask> safeHisTasks(Long instanceId) {
        List<HisTask> list = hisTaskService.getByInsId(instanceId);
        return list == null ? List.of() : list;
    }

    Task withdrawableTask(List<HisTask> history, List<Task> active, String userId) {
        if (active.size() != 1 || history.isEmpty()) return null;
        HisTask latest = Collections.max(history, Comparator.comparing(HisTask::getId));
        Task next = active.get(0);
        if (!userId.equals(latest.getApprover()) || !SkipType.PASS.getKey().equals(latest.getSkipType())
                || !Objects.equals(next.getNodeCode(), latest.getTargetNodeCode())
                || Objects.equals(latest.getNodeCode(), next.getNodeCode())) return null;
        return next;
    }

    public SlimFlowInstanceExtEntity getInsExt(Long instanceId) {
        if (instanceId == null) return null;
        return instanceExtMapper.selectOne(new LambdaQueryWrapper<SlimFlowInstanceExtEntity>()
                .eq(SlimFlowInstanceExtEntity::getInstanceId, instanceId)
                .last("LIMIT 1"));
    }

    public List<UserBrief> toUserBriefs(Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) return List.of();
        Map<String, SysUserEntity> map = approverResolver.loadUsersMap(userIds);
        List<UserBrief> list = new ArrayList<>();
        for (String id : userIds) {
            SysUserEntity u = map.get(id);
            if (u != null) {
                list.add(new UserBrief(u.getId(), u.getUsername(), safe(u.getRealName(), u.getUsername()), safe(u.getOrgName())));
            }
        }
        return list;
    }

    public PageResult<CenterItem> paginate(List<CenterItem> list, long pageNum, long pageSize) {
        long total = list.size();
        int from = (int) Math.min((pageNum - 1) * pageSize, total);
        int to = (int) Math.min(from + pageSize, total);
        return PageResult.of(total, pageNum, pageSize, list.subList(from, to));
    }

    public String formatDate(Date d) {
        if (d == null) return "";
        return LocalDateTime.ofInstant(d.toInstant(), ZoneId.systemDefault()).format(DT_FMT);
    }

    public String safe(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    public String safe(String s, String fallback) {
        return (s == null || s.isBlank()) ? fallback : s.trim();
    }

    public String nonBlank(String s, String fallback) {
        return (s == null || s.isBlank()) ? fallback : s.trim();
    }
}
