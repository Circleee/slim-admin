package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.SysNotifyChannelService;
import com.slimadmin.system.service.SysNotifyChannelService.ChannelRecord;
import com.slimadmin.system.service.SysNotifyChannelService.ChannelSaveRequest;
import com.slimadmin.system.service.SysNotifyChannelService.ChannelTestRequest;
import com.slimadmin.system.service.SysNotifyChannelService.ChannelTestResult;
import com.slimadmin.system.service.SysNotifyLogService;
import com.slimadmin.system.service.SysNotifyLogService.NotifyLogRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 通知通道配置与发送日志管理控制器
 */
@Tag(name = "通知通道与发送日志")
@RestController
@RequestMapping("/sys/notify")
@RequiredArgsConstructor
public class SysNotifyCenterController {

    private final SysNotifyChannelService channelService;
    private final SysNotifyLogService logService;

    @Operation(summary = "分页查询通知通道")
    @SaCheckPermission("sys:notify:channel:list")
    @GetMapping("/channel/page")
    public R<PageResult<ChannelRecord>> pageChannels(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String channelType,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(channelService.pageChannels(keyword, channelType, enabled, pageNum, pageSize));
    }

    @Operation(summary = "新增通知通道")
    @SaCheckPermission("sys:notify:channel:add")
    @OperLog(module = "通知通道", action = "新增通道")
    @PostMapping("/channel/save")
    public R<ChannelRecord> saveChannel(@Valid @RequestBody ChannelSaveRequest req) {
        return R.ok("新增成功", channelService.saveChannel(req));
    }

    @Operation(summary = "修改通知通道")
    @SaCheckPermission("sys:notify:channel:edit")
    @OperLog(module = "通知通道", action = "编辑通道")
    @PutMapping("/channel/update")
    public R<ChannelRecord> updateChannel(@Valid @RequestBody ChannelSaveRequest req) {
        return R.ok("保存成功", channelService.updateChannel(req));
    }

    @Operation(summary = "切换通知通道启停状态")
    @SaCheckPermission("sys:notify:channel:edit")
    @OperLog(module = "通知通道", action = "切换状态")
    @PutMapping("/channel/{id}/status")
    public R<ChannelRecord> toggleChannelStatus(@PathVariable String id, @RequestBody Map<String, Boolean> body) {
        boolean enabled = Boolean.TRUE.equals(body.get("enabled"));
        return R.ok(enabled ? "已启用" : "已停用", channelService.toggleStatus(id, enabled));
    }

    @Operation(summary = "删除通知通道")
    @SaCheckPermission("sys:notify:channel:delete")
    @OperLog(module = "通知通道", action = "删除通道")
    @DeleteMapping("/channel/{id}")
    public R<Void> deleteChannel(@PathVariable String id) {
        channelService.deleteChannel(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "向当前用户发送通道测试消息")
    @SaCheckPermission("sys:notify:channel:test")
    @OperLog(module = "通知通道", action = "通道测试")
    @PostMapping("/channel/{id}/test")
    public R<ChannelTestResult> testChannel(
            @PathVariable String id,
            @RequestBody(required = false) ChannelTestRequest req
    ) {
        ChannelTestResult res = channelService.sendTest(id, req);
        return res.success() ? R.ok(res.message(), res) : R.fail(400, res.message());
    }

    @Operation(summary = "分页查询通知发送日志")
    @SaCheckPermission("sys:notify:log:list")
    @GetMapping("/log/page")
    public R<PageResult<NotifyLogRecord>> pageLogs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String channelCode,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(logService.pageLogs(keyword, channelCode, category, status, pageNum, pageSize));
    }

    @Operation(summary = "删除单条发送日志")
    @SaCheckPermission("sys:notify:log:delete")
    @OperLog(module = "发送日志", action = "删除日志")
    @DeleteMapping("/log/{id}")
    public R<Void> deleteLog(@PathVariable String id) {
        logService.deleteLog(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "清空发送日志")
    @SaCheckPermission("sys:notify:log:delete")
    @OperLog(module = "发送日志", action = "清空日志")
    @DeleteMapping("/log/clean")
    public R<Void> cleanLogs(@RequestParam(required = false) String status) {
        logService.cleanLogs(status);
        return R.ok("已清空", null);
    }
}
