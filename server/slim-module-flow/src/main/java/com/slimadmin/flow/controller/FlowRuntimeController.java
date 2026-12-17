package com.slimadmin.flow.controller;

import com.slimadmin.flow.service.SlimFlowRuntimeService;
import com.slimadmin.flow.service.SlimFlowRuntimeService.*;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

/**
 * 审批流运行态统一接口（发起、审批动作、撤回、撤销、详情与轨迹）
 */
@Tag(name = "审批运行态接口")
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@RestController
@RequestMapping("/flow/runtime")
@RequiredArgsConstructor
public class FlowRuntimeController {

    private final SlimFlowRuntimeService runtimeService;

    public record InstanceOpReq(Long instanceId, String comment) {}

    @Operation(summary = "预演下一审批节点与候选处理人")
    @PostMapping("/preview-next")
    public R<PreviewNextResult> previewNext(@RequestBody PreviewNextRequest req) {
        return R.ok(runtimeService.previewNext(req));
    }

    @Operation(summary = "发起审批流程")
    @OperLog(module = "流程管理", action = "发起审批")
    @PostMapping("/start")
    public R<FlowStartResult> start(@RequestBody FlowStartRequest req) {
        return R.ok("发起成功", runtimeService.start(req));
    }

    @Operation(summary = "执行审批动作（同意/退回/拒绝终止/同意办结/转办/加签/减签）")
    @OperLog(module = "流程管理", action = "审批处理")
    @PostMapping("/action")
    public R<InstanceDetailView> action(@RequestBody FlowActionRequest req) {
        return R.ok("处理成功", runtimeService.executeAction(req));
    }

    @Operation(summary = "撤回上一环节审批")
    @OperLog(module = "流程管理", action = "撤回审批")
    @PostMapping("/withdraw")
    public R<InstanceDetailView> withdraw(@RequestBody InstanceOpReq req) {
        return R.ok("已撤回", runtimeService.withdraw(req.instanceId(), req.comment()));
    }

    @Operation(summary = "发起人撤销申请")
    @OperLog(module = "流程管理", action = "撤销申请")
    @PostMapping("/cancel")
    public R<InstanceDetailView> cancel(@RequestBody InstanceOpReq req) {
        return R.ok("已撤销", runtimeService.cancel(req.instanceId(), req.comment()));
    }

    @Operation(summary = "查询流程实例详情与当前人可执行按钮")
    @GetMapping("/instance/{instanceId}")
    public R<InstanceDetailView> getInstance(@PathVariable Long instanceId, @RequestParam(required = false) Long taskId) {
        return R.ok(runtimeService.getInstanceDetail(instanceId, taskId));
    }

    @Operation(summary = "按业务单据主键查询关联流程实例")
    @GetMapping("/by-biz")
    public R<InstanceDetailView> getByBiz(@RequestParam String bizType, @RequestParam String bizKey) {
        return R.ok(runtimeService.getLatestByBiz(bizType, bizKey));
    }

    @Operation(summary = "查询审批轨迹时间线与流程图高亮数据")
    @GetMapping("/track/{instanceId}")
    public R<FlowTrackView> getTrack(@PathVariable Long instanceId) {
        return R.ok(runtimeService.getTrack(instanceId));
    }
}
