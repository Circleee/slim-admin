package com.slimadmin.flow.service;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.slimadmin.flow.model.FlowTreeModels.FlowTreeNode;
import com.slimadmin.flow.model.FlowTreeModels.FlowVarSchema;
import com.slimadmin.flow.model.FlowTreeModels.NodeButtonConfig;
import com.slimadmin.framework.web.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 审批引擎运行态统一门面服务（委托给 FlowStartService / FlowTaskActionService / FlowQueryService）
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Service
@RequiredArgsConstructor
public class SlimFlowRuntimeService {

    private final FlowStartService startService;
    private final FlowTaskActionService taskActionService;
    private final FlowQueryService queryService;

    // ===== DTO Records =====

    public record UserBrief(String id, String username, String realName, String orgName) {}

    public record PreviewNextRequest(
            String flowCode,
            Long instanceId,
            Long taskId,
            Map<String, Object> variables
    ) {}

    public record PreviewNextResult(
            String nextNodeCode,
            String nextNodeName,
            String nextNodeKind,
            String approveMode,
            String selectMode,
            List<UserBrief> candidates
    ) {}

    public record FlowStartRequest(
            String flowCode,
            String bizType,
            String bizKey,
            String bizRef,
            String title,
            Map<String, Object> bizSummary,
            List<String> attachments,
            Map<String, Object> variables,
            List<String> selectedNextAssignees,
            String comment
    ) {}

    public record FlowStartResult(
            @JsonSerialize(using = ToStringSerializer.class) Long instanceId,
            String instanceNo,
            String title,
            String bizStatus,
            List<String> currentNodeNames
    ) {}

    public record FlowActionRequest(
            Long taskId,
            String action,
            String comment,
            String targetNodeCode,
            List<String> targetUserIds,
            List<String> selectedNextAssignees,
            Map<String, Object> variables
    ) {}

    public record ActiveTaskView(
            @JsonSerialize(using = ToStringSerializer.class) Long taskId,
            String nodeCode,
            String nodeName,
            String approveMode,
            List<NodeButtonConfig> buttons,
            List<ReturnTargetOption> returnTargets,
            Map<String, String> fieldPerms
    ) {}

    public record ReturnTargetOption(String nodeCode, String nodeName) {}

    public record InstanceDetailView(
            @JsonSerialize(using = ToStringSerializer.class) Long instanceId,
            String instanceNo,
            @JsonSerialize(using = ToStringSerializer.class) Long defId,
            String flowCode,
            String flowName,
            String title,
            String bizType,
            String bizKey,
            String bizRef,
            Map<String, Object> bizSummary,
            List<String> attachments,
            String starterId,
            String starterName,
            String starterOrgName,
            String bizStatus,
            String startTime,
            String endTime,
            List<String> currentNodeNames,
            List<UserBrief> currentAssignees,
            ActiveTaskView myActiveTask,
            boolean canWithdraw,
            boolean canCancel
    ) {}

    public record TrackItem(
            String id,
            String nodeCode,
            String nodeName,
            String targetNodeCode,
            String operatorId,
            String operatorName,
            String operatorOrgName,
            String action,
            String actionLabel,
            String comment,
            String time
    ) {}

    public record NodeHighlight(
            String status,
            List<String> assignees,
            String lastOperator,
            String lastComment,
            String lastTime
    ) {}

    public record FlowTrackView(
            @JsonSerialize(using = ToStringSerializer.class) Long instanceId,
            String bizStatus,
            FlowTreeNode uiTree,
            Map<String, NodeHighlight> highlightMap,
            List<TrackItem> timeline
    ) {}

    public record CenterItem(
            @JsonSerialize(using = ToStringSerializer.class) Long instanceId,
            @JsonSerialize(using = ToStringSerializer.class) Long taskId,
            String ccId,
            String instanceNo,
            String flowCode,
            String flowName,
            String title,
            String bizType,
            String bizKey,
            String bizRef,
            Map<String, Object> bizSummary,
            String starterName,
            String starterOrgName,
            String nodeCode,
            String nodeName,
            String bizStatus,
            Boolean isRead,
            String time
    ) {}

    public record StartableFlowItem(
            @JsonSerialize(using = ToStringSerializer.class) Long defId,
            String flowCode,
            String flowName,
            String catId,
            String catName,
            String icon,
            String themeColor,
            String bizType,
            String bizRef,
            List<FlowVarSchema> varSchema,
            String remark
    ) {}

    public record BadgeCount(long todoCount, long unreadCcCount) {}

    // ===== 门面委托方法 =====

    public PreviewNextResult previewNext(PreviewNextRequest req) {
        return startService.previewNext(req);
    }

    public FlowStartResult start(FlowStartRequest req) {
        return startService.start(req);
    }

    public InstanceDetailView executeAction(FlowActionRequest req) {
        return taskActionService.executeAction(req);
    }

    public InstanceDetailView withdraw(Long instanceId, String comment) {
        return taskActionService.withdraw(instanceId, comment);
    }

    public InstanceDetailView cancel(Long instanceId, String comment) {
        return taskActionService.cancel(instanceId, comment);
    }

    public InstanceDetailView getInstanceDetail(Long instanceId) {
        return queryService.getInstanceDetail(instanceId);
    }

    public InstanceDetailView getInstanceDetail(Long instanceId, Long taskId) {
        return queryService.getInstanceDetail(instanceId, taskId);
    }

    public InstanceDetailView getLatestByBiz(String bizType, String bizKey) {
        return queryService.getLatestByBiz(bizType, bizKey);
    }

    public FlowTrackView getTrack(Long instanceId) {
        return queryService.getTrack(instanceId);
    }

    public List<StartableFlowItem> listStartableFlows() {
        return queryService.listStartableFlows();
    }

    public PageResult<CenterItem> pageTodo(String title, String flowCode, long pageNum, long pageSize) {
        return queryService.pageTodo(title, flowCode, pageNum, pageSize);
    }

    public PageResult<CenterItem> pageDone(String title, String flowCode, long pageNum, long pageSize) {
        return queryService.pageDone(title, flowCode, pageNum, pageSize);
    }

    public PageResult<CenterItem> pageStarted(String title, String flowCode, String bizStatus, long pageNum, long pageSize) {
        return queryService.pageStarted(title, flowCode, bizStatus, pageNum, pageSize);
    }

    public PageResult<CenterItem> pageCc(String title, Boolean isRead, long pageNum, long pageSize) {
        return queryService.pageCc(title, isRead, pageNum, pageSize);
    }

    public void markCcRead(String ccId) {
        queryService.markCcRead(ccId);
    }

    public BadgeCount getBadge() {
        return queryService.getBadge();
    }

    public PageResult<CenterItem> pageAdminInstances(String title, String flowCode, String bizStatus,
                                                     String starterName, long pageNum, long pageSize) {
        return queryService.pageAdminInstances(title, flowCode, bizStatus, starterName, pageNum, pageSize);
    }

    public void adminReassignTask(Long taskId, List<String> newUserIds, String reason) {
        taskActionService.adminReassignTask(taskId, newUserIds, reason);
    }

    public void adminTerminateInstance(Long instanceId, String reason) {
        taskActionService.adminTerminateInstance(instanceId, reason);
    }
}
