package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.job.SysJobSchedulerService.HandlerMeta;
import com.slimadmin.system.service.SysJobService;
import com.slimadmin.system.service.SysJobService.JobLogRecord;
import com.slimadmin.system.service.SysJobService.JobRecord;
import com.slimadmin.system.service.SysJobService.JobSaveRequest;
import com.slimadmin.system.service.SysJobService.StatusToggleRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 轻量定时任务管理控制器（白名单处理器 + 动态调度 + 执行日志）
 */
@Tag(name = "定时任务管理")
@RestController
@RequestMapping("/sys/job")
@RequiredArgsConstructor
public class SysJobController {

    private final SysJobService jobService;

    @Operation(summary = "查询已注册的白名单任务处理器列表")
    @SaCheckPermission("sys:job:list")
    @GetMapping("/handlers")
    public R<List<HandlerMeta>> listHandlers() {
        return R.ok(jobService.listHandlers());
    }

    @Operation(summary = "分页查询定时任务")
    @SaCheckPermission("sys:job:list")
    @GetMapping("/page")
    public R<PageResult<JobRecord>> pageJobs(
            @RequestParam(required = false) String jobName,
            @RequestParam(required = false) String jobGroup,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(jobService.pageJobs(jobName, jobGroup, enabled, pageNum, pageSize));
    }

    @Operation(summary = "新增定时任务")
    @SaCheckPermission("sys:job:add")
    @OperLog(module = "定时任务", action = "新增任务")
    @PostMapping("/save")
    public R<JobRecord> saveJob(@Valid @RequestBody JobSaveRequest req) {
        return R.ok("新增成功", jobService.saveJob(req));
    }

    @Operation(summary = "编辑定时任务")
    @SaCheckPermission("sys:job:edit")
    @OperLog(module = "定时任务", action = "编辑任务")
    @PutMapping("/update")
    public R<JobRecord> updateJob(@Valid @RequestBody JobSaveRequest req) {
        return R.ok("保存成功", jobService.updateJob(req));
    }

    @Operation(summary = "启用或暂停定时任务")
    @SaCheckPermission("sys:job:edit")
    @OperLog(module = "定时任务", action = "切换任务状态")
    @PutMapping("/{id}/status")
    public R<JobRecord> toggleStatus(@PathVariable String id, @RequestBody StatusToggleRequest req) {
        return R.ok(req.enabled() ? "任务已启动" : "任务已暂停", jobService.toggleStatus(id, req.enabled()));
    }

    @Operation(summary = "立即手动执行一次定时任务")
    @SaCheckPermission("sys:job:run")
    @OperLog(module = "定时任务", action = "手动执行任务")
    @PostMapping("/{id}/run")
    public R<JobLogRecord> runOnce(@PathVariable String id) {
        return R.ok("执行完成", jobService.runOnce(id));
    }

    @Operation(summary = "删除定时任务")
    @SaCheckPermission("sys:job:delete")
    @OperLog(module = "定时任务", action = "删除任务")
    @DeleteMapping("/{id}")
    public R<Void> deleteJob(@PathVariable String id) {
        jobService.deleteJob(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "分页查询定时任务执行日志")
    @SaCheckPermission("sys:job:list")
    @GetMapping("/log/page")
    public R<PageResult<JobLogRecord>> pageJobLogs(
            @RequestParam(required = false) String jobId,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(jobService.pageJobLogs(jobId, status, pageNum, pageSize));
    }

    @Operation(summary = "清空任务执行日志")
    @SaCheckPermission("sys:job:delete")
    @OperLog(module = "定时任务", action = "清空执行日志")
    @DeleteMapping("/log/clean")
    public R<Void> cleanJobLogs(@RequestParam(required = false) String jobId) {
        jobService.cleanJobLogs(jobId);
        return R.ok("执行日志已清空", null);
    }
}
