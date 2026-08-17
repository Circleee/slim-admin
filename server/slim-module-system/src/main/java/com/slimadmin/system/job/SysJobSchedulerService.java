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
import org.springframework.jdbc.core.JdbcTemplate;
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
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final Map<String, SlimJobHandler> handlerMap = new LinkedHashMap<>();

    private final Map<String, ScheduledFuture<?>> scheduledTasks = new ConcurrentHashMap<>();
    private final Set<String> runningJobIds = ConcurrentHashMap.newKeySet();

    public record HandlerMeta(String code, String name, String description, String defaultParam) {}

    public SysJobSchedulerService(
            @Qualifier("fastJobTaskScheduler") ThreadPoolTaskScheduler taskScheduler,
            SysJobMapper jobMapper,
            SysJobLogMapper jobLogMapper,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            List<SlimJobHandler> handlers
    ) {
        this.taskScheduler = taskScheduler;
        this.jobMapper = jobMapper;
        this.jobLogMapper = jobLogMapper;
        this.jdbcTemplate = jdbcTemplate;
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
            ensureSchemaAndSeeds();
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

    /** 幂等建表 + 默认任务与菜单初始化（确保零手工迁移即可直接运行） */
    private void ensureSchemaAndSeeds() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sys_job (
                    id              VARCHAR(32)  PRIMARY KEY,
                    job_name        VARCHAR(128) NOT NULL,
                    job_group       VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT',
                    handler_code    VARCHAR(128) NOT NULL,
                    cron_expression VARCHAR(64)  NOT NULL,
                    job_param       TEXT         DEFAULT '',
                    concurrent      BOOLEAN      NOT NULL DEFAULT FALSE,
                    enabled         BOOLEAN      NOT NULL DEFAULT FALSE,
                    last_run_time   TIMESTAMP,
                    last_run_status SMALLINT,
                    remark          VARCHAR(500) DEFAULT '',
                    create_by       VARCHAR(64),
                    update_by       VARCHAR(64),
                    create_time     TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    update_time     TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    deleted         SMALLINT     NOT NULL DEFAULT 0
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sys_job_log (
                    id           VARCHAR(32)  PRIMARY KEY,
                    job_id       VARCHAR(32)  NOT NULL,
                    job_name     VARCHAR(128) NOT NULL,
                    handler_code VARCHAR(128) NOT NULL,
                    job_param    TEXT         DEFAULT '',
                    trigger_type VARCHAR(16)  NOT NULL DEFAULT 'AUTO',
                    status       SMALLINT     NOT NULL DEFAULT 1,
                    cost_ms      BIGINT       NOT NULL DEFAULT 0,
                    message      VARCHAR(512) DEFAULT '',
                    error_detail TEXT         DEFAULT '',
                    start_time   TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    end_time     TIMESTAMP    DEFAULT CURRENT_TIMESTAMP
                )
                """);
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_sys_job_log_job ON sys_job_log (job_id, start_time DESC)");

        // 默认预置 3 条常用运维清理任务（默认暂停状态，按需一键开启）
        jdbcTemplate.execute("""
                INSERT INTO sys_job (id, job_name, job_group, handler_code, cron_expression, job_param, concurrent, enabled, remark, create_by) VALUES
                ('job1001', '定时清理过期操作日志', 'SYSTEM', 'cleanOperLogJob',    '0 0 2 * * ?',  '{"retainDays": 90}',                    FALSE, FALSE, '每日凌晨 2 点自动清理 90 天前的操作审计日志', 'admin'),
                ('job1002', '定时清理过期登录日志', 'SYSTEM', 'cleanLoginLogJob',   '0 15 2 * * ?', '{"retainDays": 90}',                    FALSE, FALSE, '每日凌晨 2:15 自动清理 90 天前的登录审计日志', 'admin'),
                ('job1003', '定时清理过期临时文件', 'SYSTEM', 'cleanOrphanFileJob', '0 30 3 * * ?', '{"category": "temp", "retainDays": 7}', FALSE, FALSE, '每日凌晨 3:30 清理 temp 分类下超过 7 天的临时附件', 'admin')
                ON CONFLICT (id) DO NOTHING
                """);

        // 幂等补齐「服务监控」「定时任务」菜单与超级管理员授权
        jdbcTemplate.execute("""
                INSERT INTO sys_menu (id, module_code, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled) VALUES
                ('404',  'admin', '400', 'C', '服务监控', '/log/monitor', 'Cpu',   'sys:monitor:view', 4, TRUE, FALSE),
                ('210',  'admin', '500', 'C', '定时任务', '/sys/job',     'Timer', 'sys:job:list',     4, TRUE, FALSE),
                ('2101', 'admin', '210', 'F', '任务新增', '',             '',      'sys:job:add',      1, TRUE, FALSE),
                ('2102', 'admin', '210', 'F', '任务编辑', '',             '',      'sys:job:edit',     2, TRUE, FALSE),
                ('2103', 'admin', '210', 'F', '任务删除', '',             '',      'sys:job:delete',   3, TRUE, FALSE),
                ('2104', 'admin', '210', 'F', '立即执行', '',             '',      'sys:job:run',      4, TRUE, FALSE)
                ON CONFLICT (id) DO NOTHING
                """);
        jdbcTemplate.execute("""
                INSERT INTO sys_role_menu (role_id, menu_id)
                SELECT '1', id FROM sys_menu WHERE id IN ('404', '210', '2101', '2102', '2103', '2104')
                ON CONFLICT (role_id, menu_id) DO NOTHING
                """);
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
