package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.framework.excel.SlimExcelUtil;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.SysLogService;
import com.slimadmin.system.service.SysLogService.ActivityTrendSummary;
import com.slimadmin.system.service.SysLogService.ExportFile;
import com.slimadmin.system.service.SysLogService.LoginLogRecord;
import com.slimadmin.system.service.SysLogService.OperLogRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

/**
 * 审计日志查询与维护（操作日志 + 登录日志）
 */
@Tag(name = "日志审计")
@RestController
@RequestMapping("/sys/log")
@RequiredArgsConstructor
public class SysLogController {

    private final SysLogService logService;

    @Operation(summary = "分页查询操作日志")
    @SaCheckPermission("sys:operlog:list")
    @GetMapping("/oper/page")
    public R<PageResult<OperLogRecord>> pageOperLogs(
            @RequestParam(required = false) String module,
            @RequestParam(required = false) String operUsername,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(logService.pageOperLogs(module, operUsername, status, pageNum, pageSize));
    }

    @Operation(summary = "删除单条操作日志")
    @SaCheckPermission("sys:operlog:delete")
    @DeleteMapping("/oper/{id}")
    public R<Void> deleteOperLog(@PathVariable String id) {
        logService.deleteOperLog(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "清空操作日志")
    @SaCheckPermission("sys:operlog:delete")
    @DeleteMapping("/oper/clean")
    public R<Void> cleanOperLogs() {
        logService.cleanOperLogs();
        return R.ok("操作日志已清空", null);
    }

    @Operation(summary = "导出操作日志（Excel .xlsx）")
    @SaCheckPermission("sys:operlog:list")
    @GetMapping("/oper/export")
    public void exportOperLogs(
            @RequestParam(required = false) String module,
            @RequestParam(required = false) String operUsername,
            @RequestParam(required = false) Integer status,
            HttpServletResponse response
    ) throws IOException {
        ExportFile file = logService.exportOperLogs(module, operUsername, status);
        SlimExcelUtil.writeResponse(response, file.filename(), file.bytes());
    }

    @Operation(summary = "分页查询登录日志")
    @SaCheckPermission("sys:loginlog:list")
    @GetMapping("/login/page")
    public R<PageResult<LoginLogRecord>> pageLoginLogs(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(logService.pageLoginLogs(username, status, pageNum, pageSize));
    }

    @Operation(summary = "删除单条登录日志")
    @SaCheckPermission("sys:loginlog:delete")
    @DeleteMapping("/login/{id}")
    public R<Void> deleteLoginLog(@PathVariable String id) {
        logService.deleteLoginLog(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "清空登录日志")
    @SaCheckPermission("sys:loginlog:delete")
    @DeleteMapping("/login/clean")
    public R<Void> cleanLoginLogs() {
        logService.cleanLoginLogs();
        return R.ok("登录日志已清空", null);
    }

    @Operation(summary = "查询近 N 天系统活跃趋势（登录与操作频次）")
    @GetMapping("/activity-trend")
    public R<ActivityTrendSummary> activityTrend(@RequestParam(defaultValue = "7") int days) {
        return R.ok(logService.getActivityTrend(days));
    }

    @Operation(summary = "导出登录日志（Excel .xlsx）")
    @SaCheckPermission("sys:loginlog:list")
    @GetMapping("/login/export")
    public void exportLoginLogs(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) Integer status,
            HttpServletResponse response
    ) throws IOException {
        ExportFile file = logService.exportLoginLogs(username, status);
        SlimExcelUtil.writeResponse(response, file.filename(), file.bytes());
    }
}
