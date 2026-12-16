package com.slimadmin.supervise.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.supervise.cdc.CdcOrchestratorService;
import com.slimadmin.supervise.domain.SupAlertEntity;
import com.slimadmin.supervise.domain.SupCdcEventEntity;
import com.slimadmin.supervise.domain.SupRuleEntity;
import com.slimadmin.supervise.domain.SupWhitelistEntity;
import com.slimadmin.supervise.engine.SuperviseRuleEngine;
import com.slimadmin.supervise.mapper.SupAlertMapper;
import com.slimadmin.supervise.mapper.SupCdcEventMapper;
import com.slimadmin.supervise.mapper.SupRuleMapper;
import com.slimadmin.supervise.mapper.SupWhitelistMapper;
import com.slimadmin.supervise.model.DataChangeEvent;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

/**
 * 数据监督核心处理流水线：消费 CDC 事件、规则判定、白名单与静默降噪、预警落库与定时 SQL 巡检调度
 */
@Slf4j
@Service
@Order(20)
public class SupervisePipelineService implements ApplicationRunner {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbcTemplate;
    private final SupCdcEventMapper eventMapper;
    private final SupRuleMapper ruleMapper;
    private final SupAlertMapper alertMapper;
    private final SupWhitelistMapper whitelistMapper;
    private final SupAlertLevelService levelService;
    private final CdcOrchestratorService orchestrator;
    private final SuperviseRuleEngine ruleEngine;
    private final SuperviseSseBroker sseBroker;
    private final SuperviseSchemaInitializer schemaInitializer;
    private final SuperviseAlertNotifier alertNotifier;
    private final ThreadPoolTaskScheduler taskScheduler;
    private final ObjectMapper objectMapper;

    /** 静默防风暴冷却缓存：key = ruleId:pkValue -> 冷却截止 epochMillis */
    private final Map<String, Long> silenceCooldown = new ConcurrentHashMap<>();
    /** 定时 SQL 巡检任务句柄 */
    private final Map<String, ScheduledFuture<?>> sqlSchedules = new ConcurrentHashMap<>();

    public SupervisePipelineService(
            JdbcTemplate jdbcTemplate,
            SupCdcEventMapper eventMapper,
            SupRuleMapper ruleMapper,
            SupAlertMapper alertMapper,
            SupWhitelistMapper whitelistMapper,
            SupAlertLevelService levelService,
            CdcOrchestratorService orchestrator,
            SuperviseRuleEngine ruleEngine,
            SuperviseSseBroker sseBroker,
            SuperviseSchemaInitializer schemaInitializer,
            SuperviseAlertNotifier alertNotifier,
            @Qualifier("fastJobTaskScheduler") ThreadPoolTaskScheduler taskScheduler,
            ObjectMapper objectMapper
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.eventMapper = eventMapper;
        this.ruleMapper = ruleMapper;
        this.alertMapper = alertMapper;
        this.whitelistMapper = whitelistMapper;
        this.levelService = levelService;
        this.orchestrator = orchestrator;
        this.ruleEngine = ruleEngine;
        this.sseBroker = sseBroker;
        this.schemaInitializer = schemaInitializer;
        this.alertNotifier = alertNotifier;
        this.taskScheduler = taskScheduler;
        this.objectMapper = objectMapper;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            schemaInitializer.ensureSchemaAndSeeds();
            orchestrator.bindEventSink(this::onChangeEvent);
            ruleEngine.reloadCdcRules();
            reloadSqlSchedules();
            orchestrator.startAllEnabledSources();
        } catch (Exception e) {
            log.warn("初始化数据监督中心跳过：{}", e.getMessage());
        }
    }

    @PreDestroy
    public void shutdown() {
        for (ScheduledFuture<?> f : sqlSchedules.values()) {
            try {
                f.cancel(false);
            } catch (Exception ignored) {
            }
        }
        sqlSchedules.clear();
    }

    /**
     * 核心流水线入口：统一承接来自 Debezium / PG 触发器 / 跨库快照轮询 / Webhook 的标准化变更事件
     */
    public SupCdcEventEntity onChangeEvent(DataChangeEvent event) {
        if (event == null) {
            return null;
        }

        // 1. 持久化标准化变更事件
        SupCdcEventEntity evEntity = new SupCdcEventEntity();
        evEntity.setSourceId(event.sourceId());
        evEntity.setSourceCode(event.sourceCode());
        evEntity.setTableName(event.tableName());
        evEntity.setCaptureMode(event.captureMode());
        evEntity.setOpType(event.opType());
        evEntity.setPkValue(event.pkValue());
        evEntity.setBeforeJson(toJsonSafe(event.before()));
        evEntity.setAfterJson(toJsonSafe(event.after()));
        evEntity.setChangedFields(toJsonSafe(event.changedFields()));
        evEntity.setDiffJson(toJsonSafe(event.diffs()));
        evEntity.setEventTime(event.eventTime());
        evEntity.setMatchedRuleCount(0);
        eventMapper.insert(evEntity);

        // 2. 原子递增采集源事件统计
        if (event.sourceId() != null && !event.sourceId().isBlank()) {
            jdbcTemplate.update(
                    "UPDATE sup_cdc_source SET total_events = COALESCE(total_events, 0) + 1, last_event_time = ? WHERE id = ?",
                    event.eventTime(), event.sourceId()
            );
        }

        // 3. 实时评估绑定在该采集源上的所有启用规则
        List<SupRuleEntity> rules = ruleEngine.getActiveCdcRulesForSource(event.sourceId());
        int matchedCount = 0;
        for (SupRuleEntity rule : rules) {
            try {
                SuperviseRuleEngine.RuleEvalResult eval = ruleEngine.evaluateCdcRule(rule, event, false);
                if (!eval.matched()) {
                    if (event.pkValue() != null && !event.pkValue().isBlank()
                            && ruleEngine.evaluateAutoResolve(rule, event, false)) {
                        String reason = buildCdcResolveReason(rule, event);
                        autoResolveAlerts(rule, event.pkValue(), reason);
                    }
                    continue;
                }
                matchedCount++;
                if (isWhitelisted(rule.getId(), event.pkValue())) {
                    log.debug("预警已被白名单豁免：rule={}, pk={}", rule.getRuleCode(), event.pkValue());
                    continue;
                }
                if (isSilenced(rule, event.pkValue())) {
                    log.debug("预警处于静默冷却期，已降噪跳过：rule={}, pk={}", rule.getRuleCode(), event.pkValue());
                    continue;
                }
                createAndBroadcastAlert(rule, evEntity, event, eval);
            } catch (Exception ex) {
                log.warn("评估监督规则异常：rule={}, err={}", rule.getRuleCode(), ex.getMessage());
            }
        }

        if (matchedCount > 0) {
            evEntity.setMatchedRuleCount(matchedCount);
            eventMapper.updateById(evEntity);
        }

        // 4. 通过 SSE 向前端实时广播该变更事件
        sseBroker.broadcast("cdc_event", Map.of(
                "id", evEntity.getId(),
                "sourceId", evEntity.getSourceId(),
                "sourceCode", evEntity.getSourceCode(),
                "tableName", evEntity.getTableName(),
                "captureMode", evEntity.getCaptureMode(),
                "opType", evEntity.getOpType(),
                "pkValue", evEntity.getPkValue(),
                "changedFields", event.changedFields(),
                "matchedRuleCount", matchedCount,
                "eventTime", evEntity.getEventTime().format(DT_FMT)
        ));
        return evEntity;
    }

    /**
     * 手动或定时执行一次 SQL 巡检规则
     */
    public SuperviseRuleEngine.RuleEvalResult runSqlRuleNow(String ruleId) {
        SupRuleEntity rule = ruleMapper.selectById(ruleId);
        if (rule == null) {
            throw new BusinessException(404, "监督规则不存在");
        }
        if (!"SQL_SCHEDULE".equalsIgnoreCase(rule.getRuleType())) {
            throw new BusinessException(400, "仅定时 SQL 巡检规则支持立即巡检");
        }
        SuperviseRuleEngine.RuleEvalResult eval = ruleEngine.evaluateSqlRule(rule);
        if (eval.matched() && !isSilenced(rule, "SQL_SNAPSHOT")) {
            SupAlertEntity alert = new SupAlertEntity();
            alert.setRuleId(rule.getId());
            alert.setRuleCode(rule.getRuleCode());
            alert.setRuleName(rule.getRuleName());
            alert.setSourceCode("SQL_SCHEDULE");
            alert.setTableName(rule.getDsId());
            alert.setEventId("");
            alert.setOpType("SQL");
            alert.setPkValue("共 " + eval.sqlSnapshotRows().size() + " 条样本");
            alert.setSeverity(levelService.normalizeLevelCode(rule.getSeverity()));
            alert.setTitle(eval.renderedTitle());
            alert.setSummary(eval.renderedSummary());
            alert.setBeforeJson("{}");
            alert.setAfterJson(toJsonSafe(eval.sqlSnapshotRows()));
            alert.setDiffJson("[]");
            alert.setHitTraceJson(toJsonSafe(eval.hitTrace()));
            alert.setStatus("OPEN");
            alert.setCreateTime(LocalDateTime.now());
            alertMapper.insert(alert);
            recordRuleTriggered(rule);
            alertNotifier.notifyAlertCreated(rule, alert);
        } else if (!eval.matched() && Boolean.TRUE.equals(rule.getAutoResolve())) {
            int resolved = autoResolveAlerts(rule, null, "定时巡检复查已恢复正常，系统自动解除预警");
            if (resolved > 0) {
                List<String> mergedTrace = new ArrayList<>(eval.hitTrace());
                mergedTrace.add("✓ 已自动解除 " + resolved + " 条未闭环预警");
                return new SuperviseRuleEngine.RuleEvalResult(
                        false,
                        mergedTrace,
                        eval.renderedTitle(),
                        "已自动解除 " + resolved + " 条未闭环预警",
                        eval.sqlSnapshotRows()
                );
            }
        }
        return eval;
    }

    public void reloadAllRulesAndSchedules() {
        ruleEngine.reloadCdcRules();
        reloadSqlSchedules();
    }

    public void reloadSqlSchedules() {
        for (ScheduledFuture<?> f : sqlSchedules.values()) {
            try {
                f.cancel(false);
            } catch (Exception ignored) {
            }
        }
        sqlSchedules.clear();

        List<SupRuleEntity> sqlRules = ruleMapper.selectList(
                new LambdaQueryWrapper<SupRuleEntity>()
                        .eq(SupRuleEntity::getEnabled, true)
                        .eq(SupRuleEntity::getRuleType, "SQL_SCHEDULE")
        );
        for (SupRuleEntity rule : sqlRules) {
            String cron = rule.getCronExpression();
            if (cron == null || cron.isBlank()) {
                continue;
            }
            try {
                ScheduledFuture<?> future = taskScheduler.schedule(
                        () -> {
                            try {
                                runSqlRuleNow(rule.getId());
                            } catch (Exception e) {
                                log.warn("定时 SQL 巡检执行异常：rule={}, err={}", rule.getRuleCode(), e.getMessage());
                            }
                        },
                        new CronTrigger(cron.trim())
                );
                if (future != null) {
                    sqlSchedules.put(rule.getId(), future);
                }
            } catch (Exception e) {
                log.warn("调度 SQL 巡检规则失败：rule={}, cron={}, err={}", rule.getRuleCode(), cron, e.getMessage());
            }
        }
    }

    private String buildCdcResolveReason(SupRuleEntity rule, DataChangeEvent event) {
        if ("DELETE".equalsIgnoreCase(event.opType())) {
            return "目标记录（主键 " + event.pkValue() + "）已删除，系统自动解除预警";
        }
        if (rule.getResolveExpr() != null && !rule.getResolveExpr().isBlank()) {
            return "目标记录（主键 " + event.pkValue() + "）满足恢复条件，系统自动解除预警";
        }
        return "目标记录（主键 " + event.pkValue() + "）状态已恢复正常，系统自动解除预警";
    }

    private int autoResolveAlerts(SupRuleEntity rule, String pkValue, String reason) {
        LambdaQueryWrapper<SupAlertEntity> qw = new LambdaQueryWrapper<SupAlertEntity>()
                .eq(SupAlertEntity::getRuleId, rule.getId())
                .in(SupAlertEntity::getStatus, List.of("OPEN", "PROCESSING"));
        if (pkValue != null && !pkValue.isBlank()) {
            qw.eq(SupAlertEntity::getPkValue, pkValue);
        }
        List<SupAlertEntity> openAlerts = alertMapper.selectList(qw);
        if (openAlerts.isEmpty()) {
            return 0;
        }

        LocalDateTime now = LocalDateTime.now();
        for (SupAlertEntity alert : openAlerts) {
            alert.setStatus("AUTO_RESOLVED");
            alert.setHandlerUserId("SYSTEM");
            alert.setHandlerName("系统自动");
            alert.setHandleNote(reason);
            alert.setHandleTime(now);
            alertMapper.updateById(alert);
        }

        // 重置冷却期，确保后续若再次异常可第一时间重新触发预警
        String cooldownKey = rule.getId() + ":" + (pkValue == null || pkValue.isBlank() ? "SQL_SNAPSHOT" : pkValue);
        silenceCooldown.remove(cooldownKey);

        int count = openAlerts.size();
        alertNotifier.notifyAlertsResolved(rule, pkValue, count, reason, now);
        log.info("监督预警已自动解除：rule={}, pk={}, count={}", rule.getRuleCode(), pkValue == null ? "SQL" : pkValue, count);
        return count;
    }

    private void createAndBroadcastAlert(
            SupRuleEntity rule,
            SupCdcEventEntity evEntity,
            DataChangeEvent event,
            SuperviseRuleEngine.RuleEvalResult eval
    ) {
        SupAlertEntity alert = new SupAlertEntity();
        alert.setRuleId(rule.getId());
        alert.setRuleCode(rule.getRuleCode());
        alert.setRuleName(rule.getRuleName());
        alert.setSourceCode(event.sourceCode());
        alert.setTableName(event.tableName());
        alert.setEventId(evEntity.getId());
        alert.setOpType(event.opType());
        alert.setPkValue(event.pkValue());
        alert.setSeverity(levelService.normalizeLevelCode(rule.getSeverity()));
        alert.setTitle(eval.renderedTitle());
        alert.setSummary(eval.renderedSummary());
        alert.setBeforeJson(evEntity.getBeforeJson());
        alert.setAfterJson(evEntity.getAfterJson());
        alert.setDiffJson(evEntity.getDiffJson());
        alert.setHitTraceJson(toJsonSafe(eval.hitTrace()));
        alert.setStatus("OPEN");
        alert.setCreateTime(LocalDateTime.now());
        alertMapper.insert(alert);

        recordRuleTriggered(rule);
        alertNotifier.notifyAlertCreated(rule, alert);
    }

    private void recordRuleTriggered(SupRuleEntity rule) {
        jdbcTemplate.update(
                "UPDATE sup_rule SET trigger_count = COALESCE(trigger_count, 0) + 1, last_trigger_time = ? WHERE id = ?",
                LocalDateTime.now(), rule.getId()
        );
    }

    private boolean isWhitelisted(String ruleId, String pkValue) {
        if (ruleId == null || pkValue == null || pkValue.isBlank()) {
            return false;
        }
        List<SupWhitelistEntity> list = whitelistMapper.selectList(
                new LambdaQueryWrapper<SupWhitelistEntity>()
                        .eq(SupWhitelistEntity::getRuleId, ruleId)
                        .eq(SupWhitelistEntity::getPkValue, pkValue)
        );
        LocalDateTime now = LocalDateTime.now();
        return list.stream().anyMatch(w -> w.getExpireTime() == null || w.getExpireTime().isAfter(now));
    }

    private boolean isSilenced(SupRuleEntity rule, String pkValue) {
        int mins = rule.getSilenceMinutes() == null ? 0 : rule.getSilenceMinutes();
        if (mins <= 0) {
            return false;
        }
        String key = rule.getId() + ":" + (pkValue == null ? "" : pkValue);
        long now = System.currentTimeMillis();
        Long until = silenceCooldown.get(key);
        if (until != null && until > now) {
            return true;
        }
        silenceCooldown.put(key, now + mins * 60_000L);
        return false;
    }

    private String toJsonSafe(Object obj) {
        if (obj == null) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }
}
