package com.slimadmin.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.SysJobEntity;
import com.slimadmin.system.domain.SysJobLogEntity;
import com.slimadmin.system.job.SysJobSchedulerService;
import com.slimadmin.system.job.SysJobSchedulerService.HandlerMeta;
import com.slimadmin.system.mapper.SysJobLogMapper;
import com.slimadmin.system.mapper.SysJobMapper;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 定时任务配置与执行日志管理服务
 */
@Service
@RequiredArgsConstructor
public class SysJobService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SysJobMapper jobMapper;
    private final SysJobLogMapper jobLogMapper;
    private final SysJobSchedulerService schedulerService;

    public record JobRecord(
            String id,
            String jobName,
            String jobGroup,
            String handlerCode,
            String handlerName,
            String cronExpression,
            String jobParam,
            boolean concurrent,
            boolean enabled,
            String lastRunTime,
            Integer lastRunStatus,
            String nextRunTime,
            String remark,
            String createTime
    ) {
        static JobRecord from(SysJobEntity e, SysJobSchedulerService scheduler) {
            boolean enabled = Boolean.TRUE.equals(e.getEnabled());
            return new JobRecord(
                    e.getId(),
                    e.getJobName(),
                    e.getJobGroup() == null ? "DEFAULT" : e.getJobGroup(),
                    e.getHandlerCode(),
                    scheduler.getHandlerName(e.getHandlerCode()),
                    e.getCronExpression(),
                    e.getJobParam() == null ? "" : e.getJobParam(),
                    Boolean.TRUE.equals(e.getConcurrent()),
                    enabled,
                    e.getLastRunTime() == null ? "" : e.getLastRunTime().format(DT_FMT),
                    e.getLastRunStatus(),
                    scheduler.computeNextRunTime(e.getCronExpression(), enabled),
                    e.getRemark() == null ? "" : e.getRemark(),
                    e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
            );
        }
    }

    public record JobLogRecord(
            String id,
            String jobId,
            String jobName,
            String handlerCode,
            String jobParam,
            String triggerType,
            int status,
            long costMs,
            String message,
            String errorDetail,
            String startTime,
            String endTime
    ) {
        static JobLogRecord from(SysJobLogEntity e) {
            return new JobLogRecord(
                    e.getId(),
                    e.getJobId(),
                    e.getJobName() == null ? "" : e.getJobName(),
                    e.getHandlerCode() == null ? "" : e.getHandlerCode(),
                    e.getJobParam() == null ? "" : e.getJobParam(),
                    e.getTriggerType() == null ? "AUTO" : e.getTriggerType(),
                    e.getStatus() == null ? 1 : e.getStatus(),
                    e.getCostMs() == null ? 0L : e.getCostMs(),
                    e.getMessage() == null ? "" : e.getMessage(),
                    e.getErrorDetail() == null ? "" : e.getErrorDetail(),
                    e.getStartTime() == null ? "" : e.getStartTime().format(DT_FMT),
                    e.getEndTime() == null ? "" : e.getEndTime().format(DT_FMT)
            );
        }
    }

    public record JobSaveRequest(
            String id,
            @NotBlank(message = "任务名称不能为空") String jobName,
            String jobGroup,
            @NotBlank(message = "任务处理器不能为空") String handlerCode,
            @NotBlank(message = "Cron 表达式不能为空") String cronExpression,
            String jobParam,
            Boolean concurrent,
            Boolean enabled,
            String remark
    ) {}

    public record StatusToggleRequest(boolean enabled) {}

    public List<HandlerMeta> listHandlers() {
        return schedulerService.listHandlers();
    }

    public PageResult<JobRecord> pageJobs(String jobName, String jobGroup, Boolean enabled, long pageNum, long pageSize) {
        LambdaQueryWrapper<SysJobEntity> qw = new LambdaQueryWrapper<SysJobEntity>()
                .like(jobName != null && !jobName.isBlank(), SysJobEntity::getJobName,
                        jobName == null ? null : jobName.trim())
                .eq(jobGroup != null && !jobGroup.isBlank(), SysJobEntity::getJobGroup,
                        jobGroup == null ? null : jobGroup.trim())
                .eq(enabled != null, SysJobEntity::getEnabled, enabled)
                .orderByAsc(SysJobEntity::getId);
        Page<SysJobEntity> page = jobMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(
                page.getTotal(),
                page.getCurrent(),
                page.getSize(),
                page.getRecords().stream().map(e -> JobRecord.from(e, schedulerService)).toList()
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public JobRecord saveJob(JobSaveRequest req) {
        schedulerService.validateHandlerAndCron(req.handlerCode(), req.cronExpression(), req.jobParam());
        SysJobEntity entity = new SysJobEntity();
        entity.setJobName(req.jobName().trim());
        entity.setJobGroup(req.jobGroup() == null || req.jobGroup().isBlank() ? "SYSTEM" : req.jobGroup().trim());
        entity.setHandlerCode(req.handlerCode().trim());
        entity.setCronExpression(req.cronExpression().trim());
        entity.setJobParam(req.jobParam() == null ? "" : req.jobParam().trim());
        entity.setConcurrent(Boolean.TRUE.equals(req.concurrent()));
        entity.setEnabled(Boolean.TRUE.equals(req.enabled()));
        entity.setRemark(req.remark() == null ? "" : req.remark().trim());
        jobMapper.insert(entity);
        SysJobEntity saved = jobMapper.selectById(entity.getId());
        schedulerService.scheduleJob(saved);
        return JobRecord.from(saved, schedulerService);
    }

    @Transactional(rollbackFor = Exception.class)
    public JobRecord updateJob(JobSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "任务 ID 不能为空");
        }
        SysJobEntity existing = jobMapper.selectById(req.id());
        if (existing == null) {
            throw new BusinessException(404, "定时任务不存在");
        }
        schedulerService.validateHandlerAndCron(req.handlerCode(), req.cronExpression(), req.jobParam());
        existing.setJobName(req.jobName().trim());
        existing.setJobGroup(req.jobGroup() == null || req.jobGroup().isBlank() ? "SYSTEM" : req.jobGroup().trim());
        existing.setHandlerCode(req.handlerCode().trim());
        existing.setCronExpression(req.cronExpression().trim());
        existing.setJobParam(req.jobParam() == null ? "" : req.jobParam().trim());
        if (req.concurrent() != null) existing.setConcurrent(req.concurrent());
        if (req.enabled() != null) existing.setEnabled(req.enabled());
        if (req.remark() != null) existing.setRemark(req.remark().trim());
        jobMapper.updateById(existing);
        SysJobEntity updated = jobMapper.selectById(existing.getId());
        schedulerService.scheduleJob(updated);
        return JobRecord.from(updated, schedulerService);
    }

    @Transactional(rollbackFor = Exception.class)
    public JobRecord toggleStatus(String id, boolean enabled) {
        SysJobEntity existing = jobMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "定时任务不存在");
        }
        existing.setEnabled(enabled);
        jobMapper.updateById(existing);
        SysJobEntity updated = jobMapper.selectById(id);
        schedulerService.scheduleJob(updated);
        return JobRecord.from(updated, schedulerService);
    }

    public JobLogRecord runOnce(String id) {
        SysJobLogEntity log = schedulerService.runNow(id);
        if (log == null) {
            throw new BusinessException(404, "定时任务不存在");
        }
        return JobLogRecord.from(log);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteJob(String id) {
        SysJobEntity existing = jobMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "定时任务不存在");
        }
        schedulerService.cancelJob(id);
        jobMapper.deleteById(id);
    }

    public PageResult<JobLogRecord> pageJobLogs(String jobId, Integer status, long pageNum, long pageSize) {
        LambdaQueryWrapper<SysJobLogEntity> qw = new LambdaQueryWrapper<SysJobLogEntity>()
                .eq(jobId != null && !jobId.isBlank(), SysJobLogEntity::getJobId,
                        jobId == null ? null : jobId.trim())
                .eq(status != null, SysJobLogEntity::getStatus, status)
                .orderByDesc(SysJobLogEntity::getStartTime);
        Page<SysJobLogEntity> page = jobLogMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(
                page.getTotal(),
                page.getCurrent(),
                page.getSize(),
                page.getRecords().stream().map(JobLogRecord::from).toList()
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public void cleanJobLogs(String jobId) {
        if (jobId != null && !jobId.isBlank()) {
            jobLogMapper.delete(new LambdaQueryWrapper<SysJobLogEntity>().eq(SysJobLogEntity::getJobId, jobId.trim()));
        } else {
            jobLogMapper.delete(null);
        }
    }
}
