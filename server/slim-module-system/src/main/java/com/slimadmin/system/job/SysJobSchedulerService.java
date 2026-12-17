package com.slimadmin.system.job;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.system.domain.SysJobEntity;
import com.slimadmin.system.domain.SysJobLogEntity;
import com.slimadmin.system.mapper.SysJobLogMapper;
import com.slimadmin.system.mapper.SysJobMapper;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Service;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

/**
 * 轻量定时任务调度内核（基于 Spring ThreadPoolTaskScheduler + 白名单处理器注册）
 */
@Slf4j
@Service
@Order(15)
public class SysJobSchedulerService implements ApplicationRunner {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ThreadPoolTaskScheduler taskScheduler;
    private final SysJobMapper jobMapper;
    private final SysJobLogMapper jobLogMapper;
    private final ObjectMapper objectMapper;
    private final Map<String, SlimJobHandler> handlerMap = new LinkedHashMap<>();

    private final Map<String, ScheduledFuture<?>> scheduledTasks = new ConcurrentHashMap<>();
    private final Set<String> runningJobIds = ConcurrentHashMap.newKeySet();

    public record HandlerMeta(String code, String name, String description, String defaultParam) {}

    public SysJobSchedulerService(
            @Qualifier("fastJobTaskScheduler") ThreadPoolTaskScheduler taskScheduler,
            SysJobMapper jobMapper,
            SysJobLogMapper jobLogMapper,
            ObjectMapper objectMapper,
            List<SlimJobHandler> handlers
    ) {
        this.taskScheduler = taskScheduler;
        this.jobMapper = jobMapper;
        this.jobLogMapper = jobLogMapper;
        this.objectMapper = objectMapper;
        if (handlers != null) {
            for (SlimJobHandler h : handlers) {
                handlerMap.put(h.code(), h);
            }
        }
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            reloadAllEnabledJobs();
        } catch (Exception e) {
            log.warn("初始化定时任务调度器跳过：{}", e.getMessage());
        }
    }

    @PreDestroy
    public void shutdown() {
        for (ScheduledFuture<?> future : scheduledTasks.values()) {
            try {
                future.cancel(false);
            } catch (Exception ignored) {
            }
        }
        scheduledTasks.clear();
    }

    public List<HandlerMeta> listHandlers() {
        return handlerMap.values().stream()
                .map(h -> new HandlerMeta(h.code(), h.name(), h.description(), h.defaultParam()))
                .toList();
    }

    public String getHandlerName(String code) {
        SlimJobHandler handler = handlerMap.get(code);
        return handler != null ? handler.name() : (code == null ? "" : code);
    }

    public void validateHandlerAndCron(String handlerCode, String cronExpression, String jobParam) {
        if (handlerCode == null || !handlerMap.containsKey(handlerCode.trim())) {
            throw new BusinessException(400, "未注册的任务处理器：" + handlerCode);
        }
        if (cronExpression == null || cronExpression.isBlank()) {
            throw new BusinessException(400, "Cron 表达式不能为空");
        }
        try {
            CronExpression.parse(cronExpression.trim());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(400, "Cron 表达式格式不正确（标准 6 位：秒 分 时 日 月 周，例如 0 0 2 * * ?）");
        }
        if (jobParam != null && !jobParam.isBlank()) {
            try {
                objectMapper.readTree(jobParam.trim());
            } catch (Exception e) {
                throw new BusinessException(400, "任务参数需为合法 JSON 格式，例如 {\"retainDays\": 90}");
            }
        }
    }

    public String computeNextRunTime(String cronExpression, boolean enabled) {
        if (!enabled || cronExpression == null || cronExpression.isBlank()) {
            return "";
        }
        try {
            LocalDateTime next = CronExpression.parse(cronExpression.trim()).next(LocalDateTime.now());
            return next == null ? "" : next.format(DT_FMT);
        } catch (Exception e) {
            return "";
        }
    }

    public void reloadAllEnabledJobs() {
        scheduledTasks.keySet().forEach(this::cancelJob);
        List<SysJobEntity> jobs = jobMapper.selectList(
                new LambdaQueryWrapper<SysJobEntity>().eq(SysJobEntity::getEnabled, true)
        );
        for (SysJobEntity job : jobs) {
            scheduleJob(job);
        }
        log.info("定时任务调度器就绪：已注册处理器 {} 个，运行中任务 {} 个", handlerMap.size(), scheduledTasks.size());
    }

    public void scheduleJob(SysJobEntity job) {
        if (job == null || job.getId() == null) return;
        cancelJob(job.getId());
        if (!Boolean.TRUE.equals(job.getEnabled())) {
            return;
        }
        if (!handlerMap.containsKey(job.getHandlerCode())) {
            log.warn("跳过无效处理器的定时任务：id={}, handler={}", job.getId(), job.getHandlerCode());
            return;
        }
        try {
            CronTrigger trigger = new CronTrigger(job.getCronExpression().trim());
            ScheduledFuture<?> future = taskScheduler.schedule(() -> executeInternal(job.getId(), "AUTO"), trigger);
            if (future != null) {
                scheduledTasks.put(job.getId(), future);
            }
        } catch (Exception e) {
            log.warn("调度定时任务失败：id={}, cron={}, err={}", job.getId(), job.getCronExpression(), e.getMessage());
        }
    }

    public void cancelJob(String jobId) {
        if (jobId == null) return;
        ScheduledFuture<?> future = scheduledTasks.remove(jobId);
        if (future != null) {
            future.cancel(false);
        }
    }

    /** 立即手动执行一次并返回执行日志记录 */
    public SysJobLogEntity runNow(String jobId) {
        SysJobEntity job = jobMapper.selectById(jobId);
        if (job == null) {
            throw new BusinessException(404, "定时任务不存在");
        }
        if (!handlerMap.containsKey(job.getHandlerCode())) {
            throw new BusinessException(400, "未注册的任务处理器：" + job.getHandlerCode());
        }
        return executeInternal(jobId, "MANUAL");
    }

    private SysJobLogEntity executeInternal(String jobId, String triggerType) {
        SysJobEntity job = jobMapper.selectById(jobId);
        if (job == null) {
            return null;
        }
        boolean allowConcurrent = Boolean.TRUE.equals(job.getConcurrent());
        if (!allowConcurrent && !runningJobIds.add(jobId)) {
            SysJobLogEntity skipped = new SysJobLogEntity();
            skipped.setJobId(job.getId());
            skipped.setJobName(job.getJobName());
            skipped.setHandlerCode(job.getHandlerCode());
            skipped.setJobParam(job.getJobParam());
            skipped.setTriggerType(triggerType);
            skipped.setStatus(0);
            skipped.setCostMs(0L);
            skipped.setMessage("上次执行尚未结束，已跳过本次触发");
            skipped.setStartTime(LocalDateTime.now());
            skipped.setEndTime(LocalDateTime.now());
            jobLogMapper.insert(skipped);
            return skipped;
        }

        LocalDateTime start = LocalDateTime.now();
        long startNano = System.nanoTime();
        SysJobLogEntity logEntity = new SysJobLogEntity();
        logEntity.setJobId(job.getId());
        logEntity.setJobName(job.getJobName());
        logEntity.setHandlerCode(job.getHandlerCode());
        logEntity.setJobParam(job.getJobParam() == null ? "" : job.getJobParam());
        logEntity.setTriggerType(triggerType);
        logEntity.setStartTime(start);

        try {
            SlimJobHandler handler = handlerMap.get(job.getHandlerCode());
            if (handler == null) {
                throw new IllegalStateException("未找到任务处理器：" + job.getHandlerCode());
            }
            String summary = handler.execute(job.getJobParam());
            long costMs = Math.max(0, (System.nanoTime() - startNano) / 1_000_000);
            logEntity.setStatus(1);
            logEntity.setCostMs(costMs);
            logEntity.setMessage(summary == null || summary.isBlank() ? "执行成功" : truncate(summary, 500));
            logEntity.setErrorDetail("");
            logEntity.setEndTime(LocalDateTime.now());
            jobLogMapper.insert(logEntity);

            job.setLastRunTime(start);
            job.setLastRunStatus(1);
            jobMapper.updateById(job);
            return logEntity;
        } catch (Exception ex) {
            long costMs = Math.max(0, (System.nanoTime() - startNano) / 1_000_000);
            logEntity.setStatus(0);
            logEntity.setCostMs(costMs);
            logEntity.setMessage(truncate(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage(), 500));
            logEntity.setErrorDetail(truncate(stackTraceOf(ex), 4000));
            logEntity.setEndTime(LocalDateTime.now());
            jobLogMapper.insert(logEntity);

            job.setLastRunTime(start);
            job.setLastRunStatus(0);
            jobMapper.updateById(job);
            log.warn("定时任务执行异常：job={}, err={}", job.getJobName(), ex.getMessage());
            return logEntity;
        } finally {
            if (!allowConcurrent) {
                runningJobIds.remove(jobId);
            }
        }
    }

    private static String stackTraceOf(Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        return sw.toString();
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
