package com.slimadmin.flow.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.flow.service.SlimFlowRuntimeService;
import com.slimadmin.flow.service.SlimFlowRuntimeService.CenterItem;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 流程实例全局监控与运维干预接口
 */
@Tag(name = "流程实例监控与运维")
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@RestController
@RequestMapping("/flow/admin")
@RequiredArgsConstructor
public class FlowAdminController {

    private final SlimFlowRuntimeService runtimeService;

    public record ReassignReq(List<String> userIds, String reason) {}
    public record TerminateReq(String reason) {}

    @Operation(summary = "全局分页检索流程实例")
    @SaCheckPermission("flow:admin:list")
    @GetMapping("/instance/page")
    public R<PageResult<CenterItem>> pageInstances(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String flowCode,
            @RequestParam(required = false) String bizStatus,
            @RequestParam(required = false) String starterName,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(runtimeService.pageAdminInstances(title, flowCode, bizStatus, starterName, pageNum, pageSize));
    }

    @Operation(summary = "运维动态调整当前待办审批人")
    @SaCheckPermission("flow:admin:operate")
    @OperLog(module = "流程监控", action = "调整审批人")
    @PutMapping("/task/{taskId}/reassign")
    public R<Void> reassignTask(@PathVariable Long taskId, @RequestBody ReassignReq req) {
        runtimeService.adminReassignTask(taskId, req.userIds(), req.reason());
        return R.ok("审批人已调整", null);
    }

    @Operation(summary = "运维强制终止在途流程实例")
    @SaCheckPermission("flow:admin:operate")
    @OperLog(module = "流程监控", action = "强制终止流程")
    @PostMapping("/instance/{instanceId}/terminate")
    public R<Void> terminateInstance(@PathVariable Long instanceId, @RequestBody TerminateReq req) {
        runtimeService.adminTerminateInstance(instanceId, req.reason());
        return R.ok("流程已终止", null);
    }
}
