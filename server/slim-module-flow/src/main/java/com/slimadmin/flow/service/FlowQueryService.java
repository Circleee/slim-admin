package com.slimadmin.flow.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.flow.domain.FaFlowCategoryEntity;
import com.slimadmin.flow.domain.FaFlowCcEntity;
import com.slimadmin.flow.domain.FaFlowDefExtEntity;
import com.slimadmin.flow.domain.FaFlowInstanceExtEntity;
import com.slimadmin.flow.engine.FaApproverResolver;
import com.slimadmin.flow.engine.FaFlowExtHelper;
import com.slimadmin.flow.mapper.FaFlowCategoryMapper;
import com.slimadmin.flow.mapper.FaFlowCcMapper;
import com.slimadmin.flow.mapper.FaFlowDefExtMapper;
import com.slimadmin.flow.mapper.FaFlowInstanceExtMapper;
import com.slimadmin.flow.model.FlowTreeModels;
import com.slimadmin.flow.model.FlowTreeModels.FlowTreeNode;
import com.slimadmin.flow.model.FlowTreeModels.NodeButtonConfig;
import com.slimadmin.flow.model.FlowTreeModels.NodeExtConfig;
import com.slimadmin.flow.service.FaFlowRuntimeService.ActiveTaskView;
import com.slimadmin.flow.service.FaFlowRuntimeService.BadgeCount;
import com.slimadmin.flow.service.FaFlowRuntimeService.CenterItem;
import com.slimadmin.flow.service.FaFlowRuntimeService.FlowTrackView;
import com.slimadmin.flow.service.FaFlowRuntimeService.InstanceDetailView;
import com.slimadmin.flow.service.FaFlowRuntimeService.NodeHighlight;
import com.slimadmin.flow.service.FaFlowRuntimeService.ReturnTargetOption;
import com.slimadmin.flow.service.FaFlowRuntimeService.StartableFlowItem;
import com.slimadmin.flow.service.FaFlowRuntimeService.TrackItem;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import lombok.RequiredArgsConstructor;
import org.dromara.warm.flow.core.entity.Definition;
import org.dromara.warm.flow.core.entity.HisTask;
import org.dromara.warm.flow.core.entity.Task;
import org.dromara.warm.flow.core.entity.User;
import org.dromara.warm.flow.core.enums.*;
import org.dromara.warm.flow.core.service.DefService;
import org.dromara.warm.flow.core.service.HisTaskService;
import org.dromara.warm.flow.core.service.TaskService;
import org.dromara.warm.flow.core.service.UserService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 流程实例详情、轨迹高亮、个人审批中心与监控查询服务
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Service
@RequiredArgsConstructor
public class FlowQueryService {

    private final DefService defService;
    private final TaskService taskService;
    private final HisTaskService hisTaskService;
    private final UserService flowUserService;
    private final FaFlowCategoryMapper categoryMapper;
    private final FaFlowDefExtMapper defExtMapper;
    private final FaFlowInstanceExtMapper instanceExtMapper;
    private final FaFlowCcMapper ccMapper;
    private final FaFlowExtHelper extHelper;
    private final FaApproverResolver approverResolver;
    private final FlowRuntimeSupport support;

    public InstanceDetailView getInstanceDetail(Long instanceId) {
        return getInstanceDetail(instanceId, null);
    }

    public InstanceDetailView getInstanceDetail(Long instanceId, Long taskId) {
        FaFlowInstanceExtEntity insExt = support.getInsExt(instanceId);
        if (insExt == null) throw new BusinessException(404, "流程实例不存在");

        String curUserId = StpUtil.getLoginIdAsString();
        FaFlowDefExtEntity defExt = extHelper.getByDefId(insExt.getDefId());
        Map<String, NodeExtConfig> nodeExtMap = extHelper.parseNodeExtMap(defExt);

        List<Task> activeTasks = taskService.getByInsId(instanceId);
        List<String> currentNodeNames = new ArrayList<>();
        Set<String> allAssigneeIds = new LinkedHashSet<>();
        ActiveTaskView myActiveTask = null;

        List<HisTask> hisList = support.safeHisTasks(instanceId);
        List<ReturnTargetOption> returnTargets = buildReturnTargets(hisList);

        for (Task t : activeTasks) {
            currentNodeNames.add(support.nonBlank(t.getNodeName(), t.getNodeCode()));
            List<String> assignees = support.getTaskAssigneeIds(t.getId());
            allAssigneeIds.addAll(assignees);
            if (myActiveTask == null && (taskId == null || taskId.equals(t.getId())) && assignees.contains(curUserId)) {
                NodeExtConfig ne = nodeExtMap.get(t.getNodeCode());
                List<NodeButtonConfig> btns;
                if (NodeType.isStart(t.getNodeType())) {
                    NodeButtonConfig resubmit = new NodeButtonConfig();
                    resubmit.setCode("AGREE");
                    resubmit.setLabel("重新提交");
                    resubmit.setVisible(true);
                    resubmit.setDefaultComment("已按意见修改，重新提交");
                    btns = List.of(resubmit);
                } else {
                    btns = (ne == null || ne.getButtons() == null || ne.getButtons().isEmpty())
                            ? FlowTreeModels.defaultButtons()
                            : ne.getButtons().stream().filter(b -> Boolean.TRUE.equals(b.getVisible())).toList();
                }
                myActiveTask = new ActiveTaskView(
                        t.getId(),
                        t.getNodeCode(),
                        support.nonBlank(t.getNodeName(), t.getNodeCode()),
                        ne == null ? "OR" : support.safe(ne.getApproveMode(), "OR"),
                        btns,
                        returnTargets,
                        ne == null ? Map.of() : ne.getFieldPerms()
                );
            }
        }

        if (taskId != null && (myActiveTask == null || !"RUNNING".equals(insExt.getBizStatus()))) {
            throw new BusinessException(409, "该待办已失效，请刷新列表");
        }
        boolean canWithdraw = false;
        boolean canCancel = false;
        if ("RUNNING".equals(insExt.getBizStatus())) {
            canWithdraw = support.withdrawableTask(hisList, activeTasks, curUserId) != null;
            boolean hasApproved = hisList.stream().anyMatch(h -> !NodeType.isStart(h.getNodeType()));
            if (Objects.equals(insExt.getStarterId(), curUserId) && !hasApproved) {
                canCancel = true;
            }
        }

        return new InstanceDetailView(
                insExt.getInstanceId(),
                insExt.getInstanceNo(),
                insExt.getDefId(),
                insExt.getFlowCode(),
                insExt.getFlowName(),
                insExt.getTitle(),
                insExt.getBizType(),
                insExt.getBizKey(),
                insExt.getBizRef(),
                extHelper.parseJsonMap(insExt.getBizSummary()),
                extHelper.parseStringList(insExt.getAttachmentsJson()),
                insExt.getStarterId(),
                insExt.getStarterName(),
                insExt.getStarterOrgName(),
                insExt.getBizStatus(),
                insExt.getStartTime() == null ? "" : insExt.getStartTime().format(FlowRuntimeSupport.DT_FMT),
                insExt.getEndTime() == null ? "" : insExt.getEndTime().format(FlowRuntimeSupport.DT_FMT),
                currentNodeNames,
                support.toUserBriefs(allAssigneeIds),
                myActiveTask,
                canWithdraw,
                canCancel
        );
    }

    public InstanceDetailView getLatestByBiz(String bizType, String bizKey) {
        FaFlowInstanceExtEntity ext = instanceExtMapper.selectOne(new LambdaQueryWrapper<FaFlowInstanceExtEntity>()
                .eq(FaFlowInstanceExtEntity::getBizType, bizType)
                .eq(FaFlowInstanceExtEntity::getBizKey, bizKey)
                .orderByDesc(FaFlowInstanceExtEntity::getStartTime)
                .last("LIMIT 1"));
        if (ext == null) return null;
        return getInstanceDetail(ext.getInstanceId());
    }

    public FlowTrackView getTrack(Long instanceId) {
        FaFlowInstanceExtEntity insExt = support.getInsExt(instanceId);
        if (insExt == null) throw new BusinessException(404, "流程实例不存在");
        FaFlowDefExtEntity defExt = extHelper.getByDefId(insExt.getDefId());
        FlowTreeNode uiTree = extHelper.parseUiTree(defExt);

        List<HisTask> hisList = new ArrayList<>(support.safeHisTasks(instanceId));
        hisList.sort(Comparator.comparing(HisTask::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder())));

        Set<String> userIds = new LinkedHashSet<>();
        for (HisTask h : hisList) {
            if (h.getApprover() != null) userIds.add(h.getApprover());
        }
        List<Task> activeTasks = taskService.getByInsId(instanceId);
        Map<Long, List<String>> taskUsersMap = new HashMap<>();
        for (Task t : activeTasks) {
            List<String> uIds = support.getTaskAssigneeIds(t.getId());
            taskUsersMap.put(t.getId(), uIds);
            userIds.addAll(uIds);
        }
        Map<String, SysUserEntity> userMap = approverResolver.loadUsersMap(userIds);

        List<TrackItem> timeline = new ArrayList<>();
        Map<String, NodeHighlight> highlightMap = new LinkedHashMap<>();

        for (HisTask h : hisList) {
            if ("SYSTEM_CC".equals(h.getApprover())) continue;
            SysUserEntity u = userMap.get(h.getApprover());
            String opName = u != null ? support.safe(u.getRealName(), u.getUsername())
                    : ("SYSTEM_AUTO_PASS".equals(h.getApprover()) ? "系统自动处理" : support.safe(h.getApprover()));
            String opOrg = u != null ? support.safe(u.getOrgName()) : "";
            String actionLabel = resolveHisActionLabel(h);
            String timeStr = support.formatDate(h.getCreateTime());

            timeline.add(new TrackItem(
                    String.valueOf(h.getId()),
                    h.getNodeCode(),
                    support.nonBlank(h.getNodeName(), h.getNodeCode()),
                    support.safe(h.getTargetNodeCode()),
                    support.safe(h.getApprover()),
                    opName,
                    opOrg,
                    support.safe(h.getSkipType()),
                    actionLabel,
                    support.safe(h.getMessage()),
                    timeStr
            ));

            String status = "REJECT".equalsIgnoreCase(h.getSkipType())
                    || FlowStatus.TERMINATE.getKey().equals(h.getFlowStatus())
                    ? "REJECTED" : "DONE";
            highlightMap.put(h.getNodeCode(), new NodeHighlight(status, List.of(opName), opName, support.safe(h.getMessage()), timeStr));
        }

        List<FaFlowCcEntity> ccList = ccMapper.selectList(
                new LambdaQueryWrapper<FaFlowCcEntity>().eq(FaFlowCcEntity::getInstanceId, instanceId));
        Map<String, List<FaFlowCcEntity>> ccByNode = ccList.stream()
                .collect(Collectors.groupingBy(c -> support.safe(c.getNodeCode())));
        for (Map.Entry<String, List<FaFlowCcEntity>> entry : ccByNode.entrySet()) {
            List<String> names = entry.getValue().stream().map(FaFlowCcEntity::getUserName).distinct().toList();
            String t = entry.getValue().get(0).getCreateTime() == null ? "" : entry.getValue().get(0).getCreateTime().format(FlowRuntimeSupport.DT_FMT);
            highlightMap.put(entry.getKey(), new NodeHighlight("DONE", names, String.join("、", names), "已抄送", t));
        }

        for (Task t : activeTasks) {
            List<String> names = taskUsersMap.getOrDefault(t.getId(), List.of()).stream()
                    .map(uid -> {
                        SysUserEntity u = userMap.get(uid);
                        return u != null ? support.safe(u.getRealName(), u.getUsername()) : uid;
                    }).toList();
            highlightMap.put(t.getNodeCode(), new NodeHighlight("ACTIVE", names, "", "审批中", support.formatDate(t.getCreateTime())));
        }

        if ("APPROVED".equals(insExt.getBizStatus())) {
            highlightMap.put("end", new NodeHighlight("DONE", List.of(), "系统", "已办结",
                    insExt.getEndTime() == null ? "" : insExt.getEndTime().format(FlowRuntimeSupport.DT_FMT)));
        } else if ("REJECTED".equals(insExt.getBizStatus()) || "TERMINATED".equals(insExt.getBizStatus())) {
            highlightMap.put("end", new NodeHighlight("REJECTED", List.of(), "系统", "已终止",
                    insExt.getEndTime() == null ? "" : insExt.getEndTime().format(FlowRuntimeSupport.DT_FMT)));
        }

        return new FlowTrackView(instanceId, insExt.getBizStatus(), uiTree, highlightMap, timeline);
    }

    public List<StartableFlowItem> listStartableFlows() {
        List<FaFlowCategoryEntity> cats = categoryMapper.selectList(new LambdaQueryWrapper<FaFlowCategoryEntity>()
                .eq(FaFlowCategoryEntity::getDisabled, false)
                .orderByAsc(FaFlowCategoryEntity::getSortNo));
        Map<String, String> catNameMap = cats.stream()
                .collect(Collectors.toMap(FaFlowCategoryEntity::getId, FaFlowCategoryEntity::getCatName, (a, b) -> a));

        List<FaFlowDefExtEntity> exts = defExtMapper.selectList(
                new LambdaQueryWrapper<FaFlowDefExtEntity>().orderByDesc(FaFlowDefExtEntity::getDefId));

        Map<String, StartableFlowItem> byCode = new LinkedHashMap<>();
        for (FaFlowDefExtEntity ext : exts) {
            if (byCode.containsKey(ext.getFlowCode())) continue;
            Definition wfDef = defService.getById(ext.getDefId());
            if (wfDef == null) continue;
            if (!Objects.equals(wfDef.getIsPublish(), PublishStatus.PUBLISHED.getKey())) continue;
            if (Objects.equals(wfDef.getActivityStatus(), ActivityStatus.SUSPENDED.getKey())) continue;
            byCode.put(ext.getFlowCode(), new StartableFlowItem(
                    ext.getDefId(),
                    ext.getFlowCode(),
                    ext.getFlowName(),
                    ext.getCatId(),
                    catNameMap.getOrDefault(ext.getCatId(), "通用流程"),
                    support.nonBlank(ext.getIcon(), "Stamp"),
                    support.nonBlank(ext.getThemeColor(), "#165DFF"),
                    support.nonBlank(ext.getBizType(), "SUMMARY"),
                    support.safe(ext.getBizRef()),
                    extHelper.parseVarSchema(ext),
                    support.safe(ext.getRemark())
            ));
        }
        return new ArrayList<>(byCode.values());
    }

    public PageResult<CenterItem> pageTodo(String title, String flowCode, long pageNum, long pageSize) {
        String userId = StpUtil.getLoginIdAsString();
        List<User> myFlowUsers = flowUserService.listByProcessedBys(null, userId, UserType.APPROVAL.getKey(), UserType.TRANSFER.getKey(), UserType.DEPUTE.getKey());
        if (myFlowUsers == null || myFlowUsers.isEmpty()) {
            return PageResult.of(0, pageNum, pageSize, List.of());
        }
        Set<Long> myTaskIds = myFlowUsers.stream().map(User::getAssociated).collect(Collectors.toCollection(LinkedHashSet::new));
        List<Task> tasks = new ArrayList<>();
        for (Long tid : myTaskIds) {
            Task t = taskService.getById(tid);
            if (t != null) tasks.add(t);
        }
        tasks.sort(Comparator.comparing(Task::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder())).reversed());

        List<CenterItem> items = new ArrayList<>();
        for (Task t : tasks) {
            FaFlowInstanceExtEntity ext = support.getInsExt(t.getInstanceId());
            if (ext == null || !"RUNNING".equals(ext.getBizStatus())) continue;
            if (!matchesFilter(ext, title, flowCode)) continue;
            items.add(new CenterItem(
                    ext.getInstanceId(), t.getId(), null, ext.getInstanceNo(),
                    ext.getFlowCode(), ext.getFlowName(), ext.getTitle(),
                    ext.getBizType(), ext.getBizKey(), ext.getBizRef(),
                    extHelper.parseJsonMap(ext.getBizSummary()),
                    ext.getStarterName(), ext.getStarterOrgName(),
                    t.getNodeCode(), support.nonBlank(t.getNodeName(), t.getNodeCode()),
                    ext.getBizStatus(), null, support.formatDate(t.getCreateTime())
            ));
        }
        return support.paginate(items, pageNum, pageSize);
    }

    public PageResult<CenterItem> pageDone(String title, String flowCode, long pageNum, long pageSize) {
        String userId = StpUtil.getLoginIdAsString();
        HisTask query = org.dromara.warm.flow.core.FlowEngine.newHisTask().setApprover(userId);
        List<HisTask> hisList = hisTaskService.list(query);
        if (hisList == null || hisList.isEmpty()) {
            return PageResult.of(0, pageNum, pageSize, List.of());
        }
        hisList.sort(Comparator.comparing(HisTask::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder())).reversed());

        Map<Long, HisTask> latestByIns = new LinkedHashMap<>();
        for (HisTask h : hisList) {
            if (NodeType.isStart(h.getNodeType())) continue;
            latestByIns.putIfAbsent(h.getInstanceId(), h);
        }

        List<CenterItem> items = new ArrayList<>();
        for (HisTask h : latestByIns.values()) {
            FaFlowInstanceExtEntity ext = support.getInsExt(h.getInstanceId());
            if (ext == null || !matchesFilter(ext, title, flowCode)) continue;
            items.add(new CenterItem(
                    ext.getInstanceId(), h.getTaskId(), null, ext.getInstanceNo(),
                    ext.getFlowCode(), ext.getFlowName(), ext.getTitle(),
                    ext.getBizType(), ext.getBizKey(), ext.getBizRef(),
                    extHelper.parseJsonMap(ext.getBizSummary()),
                    ext.getStarterName(), ext.getStarterOrgName(),
                    h.getNodeCode(), support.nonBlank(h.getNodeName(), h.getNodeCode()),
                    ext.getBizStatus(), null, support.formatDate(h.getCreateTime())
            ));
        }
        return support.paginate(items, pageNum, pageSize);
    }

    public PageResult<CenterItem> pageStarted(String title, String flowCode, String bizStatus, long pageNum, long pageSize) {
        String userId = StpUtil.getLoginIdAsString();
        LambdaQueryWrapper<FaFlowInstanceExtEntity> qw = new LambdaQueryWrapper<FaFlowInstanceExtEntity>()
                .eq(FaFlowInstanceExtEntity::getStarterId, userId)
                .like(title != null && !title.isBlank(), FaFlowInstanceExtEntity::getTitle, title == null ? null : title.trim())
                .eq(flowCode != null && !flowCode.isBlank(), FaFlowInstanceExtEntity::getFlowCode, flowCode)
                .eq(bizStatus != null && !bizStatus.isBlank(), FaFlowInstanceExtEntity::getBizStatus, bizStatus)
                .orderByDesc(FaFlowInstanceExtEntity::getStartTime);
        return toInstanceCenterPage(instanceExtMapper.selectList(qw), pageNum, pageSize);
    }

    public PageResult<CenterItem> pageCc(String title, Boolean isRead, long pageNum, long pageSize) {
        String userId = StpUtil.getLoginIdAsString();
        List<FaFlowCcEntity> ccList = ccMapper.selectList(new LambdaQueryWrapper<FaFlowCcEntity>()
                .eq(FaFlowCcEntity::getUserId, userId)
                .eq(isRead != null, FaFlowCcEntity::getIsRead, isRead)
                .orderByDesc(FaFlowCcEntity::getCreateTime));
        List<CenterItem> items = new ArrayList<>();
        for (FaFlowCcEntity cc : ccList) {
            FaFlowInstanceExtEntity ext = support.getInsExt(cc.getInstanceId());
            if (ext == null || !matchesFilter(ext, title, null)) continue;
            items.add(new CenterItem(
                    ext.getInstanceId(), null, cc.getId(), ext.getInstanceNo(),
                    ext.getFlowCode(), ext.getFlowName(), ext.getTitle(),
                    ext.getBizType(), ext.getBizKey(), ext.getBizRef(),
                    extHelper.parseJsonMap(ext.getBizSummary()),
                    ext.getStarterName(), ext.getStarterOrgName(),
                    cc.getNodeCode(), support.nonBlank(cc.getNodeName(), "抄送"),
                    ext.getBizStatus(), Boolean.TRUE.equals(cc.getIsRead()),
                    cc.getCreateTime() == null ? "" : cc.getCreateTime().format(FlowRuntimeSupport.DT_FMT)
            ));
        }
        return support.paginate(items, pageNum, pageSize);
    }

    public void markCcRead(String ccId) {
        String userId = StpUtil.getLoginIdAsString();
        FaFlowCcEntity cc = ccMapper.selectById(ccId);
        if (cc != null && Objects.equals(cc.getUserId(), userId) && !Boolean.TRUE.equals(cc.getIsRead())) {
            cc.setIsRead(true);
            cc.setReadTime(LocalDateTime.now());
            ccMapper.updateById(cc);
        }
    }

    public BadgeCount getBadge() {
        String userId = StpUtil.getLoginIdAsString();
        long todo = pageTodo(null, null, 1, 1).getTotal();
        long unreadCc = ccMapper.selectCount(new LambdaQueryWrapper<FaFlowCcEntity>()
                .eq(FaFlowCcEntity::getUserId, userId)
                .eq(FaFlowCcEntity::getIsRead, false));
        return new BadgeCount(todo, unreadCc);
    }

    public PageResult<CenterItem> pageAdminInstances(String title, String flowCode, String bizStatus,
                                                     String starterName, long pageNum, long pageSize) {
        LambdaQueryWrapper<FaFlowInstanceExtEntity> qw = new LambdaQueryWrapper<FaFlowInstanceExtEntity>()
                .like(title != null && !title.isBlank(), FaFlowInstanceExtEntity::getTitle, title == null ? null : title.trim())
                .eq(flowCode != null && !flowCode.isBlank(), FaFlowInstanceExtEntity::getFlowCode, flowCode)
                .eq(bizStatus != null && !bizStatus.isBlank(), FaFlowInstanceExtEntity::getBizStatus, bizStatus)
                .like(starterName != null && !starterName.isBlank(), FaFlowInstanceExtEntity::getStarterName, starterName == null ? null : starterName.trim())
                .orderByDesc(FaFlowInstanceExtEntity::getStartTime);
        return toInstanceCenterPage(instanceExtMapper.selectList(qw), pageNum, pageSize);
    }

    private PageResult<CenterItem> toInstanceCenterPage(List<FaFlowInstanceExtEntity> list, long pageNum, long pageSize) {
        List<CenterItem> items = list.stream().map(ext -> {
            List<Task> active = taskService.getByInsId(ext.getInstanceId());
            String curNode = active.isEmpty() ? ("APPROVED".equals(ext.getBizStatus()) ? "已办结" : "已结束")
                    : active.stream().map(Task::getNodeName).distinct().collect(Collectors.joining("、"));
            return new CenterItem(
                    ext.getInstanceId(), active.isEmpty() ? null : active.get(0).getId(), null,
                    ext.getInstanceNo(), ext.getFlowCode(), ext.getFlowName(), ext.getTitle(),
                    ext.getBizType(), ext.getBizKey(), ext.getBizRef(),
                    extHelper.parseJsonMap(ext.getBizSummary()),
                    ext.getStarterName(), ext.getStarterOrgName(),
                    active.isEmpty() ? "" : active.get(0).getNodeCode(),
                    curNode, ext.getBizStatus(), null,
                    ext.getStartTime() == null ? "" : ext.getStartTime().format(FlowRuntimeSupport.DT_FMT)
            );
        }).toList();
        return support.paginate(items, pageNum, pageSize);
    }

    private List<ReturnTargetOption> buildReturnTargets(List<HisTask> hisList) {
        Map<String, String> seen = new LinkedHashMap<>();
        for (HisTask h : hisList) {
            if ("SYSTEM_CC".equals(h.getApprover())) continue;
            if (h.getNodeCode() != null && !seen.containsKey(h.getNodeCode())) {
                seen.put(h.getNodeCode(), support.nonBlank(h.getNodeName(), h.getNodeCode()));
            }
        }
        return seen.entrySet().stream().map(e -> new ReturnTargetOption(e.getKey(), e.getValue())).toList();
    }

    private String resolveHisActionLabel(HisTask h) {
        if (NodeType.isStart(h.getNodeType())) return "发起申请";
        if (FlowStatus.TERMINATE.getKey().equals(h.getFlowStatus())) return "终止流程";
        if (SkipType.REJECT.getKey().equalsIgnoreCase(h.getSkipType())) return "退回修改";
        if (Objects.equals(h.getCooperateType(), CooperateType.TRANSFER.getKey())) return "转办";
        if (Objects.equals(h.getCooperateType(), CooperateType.ADD_SIGNATURE.getKey())) return "加签";
        if (Objects.equals(h.getCooperateType(), CooperateType.REDUCTION_SIGNATURE.getKey())) return "减签";
        return "审批通过";
    }

    private boolean matchesFilter(FaFlowInstanceExtEntity ext, String title, String flowCode) {
        if (title != null && !title.isBlank() && !support.safe(ext.getTitle()).contains(title.trim())) return false;
        if (flowCode != null && !flowCode.isBlank() && !flowCode.trim().equals(ext.getFlowCode())) return false;
        return true;
    }
}
