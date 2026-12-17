package com.slimadmin.flow.controller;

import com.slimadmin.flow.service.SlimFlowRuntimeService;
import com.slimadmin.flow.service.SlimFlowRuntimeService.*;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 个人审批中心接口（可发起广场、我的待办、我的已办、我发起的、抄送我的、角标计数）
 */
@Tag(name = "个人审批中心")
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@RestController
@RequestMapping("/flow/center")
@RequiredArgsConstructor
public class FlowCenterController {

    private final SlimFlowRuntimeService runtimeService;

    @Operation(summary = "查询当前用户可发起的审批流程列表")
    @GetMapping("/startable")
    public R<List<StartableFlowItem>> listStartable() {
        return R.ok(runtimeService.listStartableFlows());
    }

    @Operation(summary = "分页查询我的待办")
    @GetMapping("/todo")
    public R<PageResult<CenterItem>> pageTodo(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String flowCode,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(runtimeService.pageTodo(title, flowCode, pageNum, pageSize));
    }

    @Operation(summary = "分页查询我的已办")
    @GetMapping("/done")
    public R<PageResult<CenterItem>> pageDone(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String flowCode,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(runtimeService.pageDone(title, flowCode, pageNum, pageSize));
    }

    @Operation(summary = "分页查询我发起的")
    @GetMapping("/started")
    public R<PageResult<CenterItem>> pageStarted(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String flowCode,
            @RequestParam(required = false) String bizStatus,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(runtimeService.pageStarted(title, flowCode, bizStatus, pageNum, pageSize));
    }

    @Operation(summary = "分页查询抄送我的")
    @GetMapping("/cc")
    public R<PageResult<CenterItem>> pageCc(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Boolean isRead,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(runtimeService.pageCc(title, isRead, pageNum, pageSize));
    }

    @Operation(summary = "标记抄送记录已读")
    @PostMapping("/cc/{ccId}/read")
    public R<Void> markCcRead(@PathVariable String ccId) {
        runtimeService.markCcRead(ccId);
        return R.ok("已读", null);
    }

    @Operation(summary = "查询待办与未读抄送角标计数")
    @GetMapping("/badge")
    public R<BadgeCount> badge() {
        return R.ok(runtimeService.getBadge());
    }
}
