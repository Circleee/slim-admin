package com.slimadmin.supervise.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.notify.MessageDispatcher;
import com.slimadmin.framework.notify.MessageSendRequest;
import com.slimadmin.supervise.cdc.CdcOrchestratorService;
import com.slimadmin.supervise.domain.*;
import com.slimadmin.supervise.engine.SuperviseRuleEngine;
import com.slimadmin.supervise.mapper.*;
import com.slimadmin.supervise.model.DataChangeEvent;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;

/**
 * 数据监督核心处理流水线：初始化元数据、消费 CDC 事件、规则判定、静默降噪、预警落库、SSE 推送与通知分发
 */
@Slf4j
@Service
@Order(20)
public class SupervisePipelineService implements ApplicationRunner {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbcTemplate;
    private final SupCdcSourceMapper sourceMapper;
    private final SupCdcEventMapper eventMapper;
    private final SupRuleMapper ruleMapper;
    private final SupAlertMapper alertMapper;
    private final SupWhitelistMapper whitelistMapper;
    private final ObjectProvider<MessageDispatcher> messageDispatcherProvider;
    private final SupAlertLevelService levelService;
    private final CdcOrchestratorService orchestrator;
    private final SuperviseRuleEngine ruleEngine;
    private final SuperviseSseBroker sseBroker;
    private final ThreadPoolTaskScheduler taskScheduler;
    private final ObjectMapper objectMapper;

    /** 静默防风暴冷却缓存：key = ruleId:pkValue -> 冷却截止 epochMillis */
    private final Map<String, Long> silenceCooldown = new ConcurrentHashMap<>();
    /** 定时 SQL 巡检任务句柄 */
    private final Map<String, ScheduledFuture<?>> sqlSchedules = new ConcurrentHashMap<>();
    /** 异步 Webhook 推送线程池 */
    private final ExecutorService notifyExecutor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "fa-sup-notify");
        t.setDaemon(true);
        return t;
    });
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public SupervisePipelineService(
            JdbcTemplate jdbcTemplate,
            SupCdcSourceMapper sourceMapper,
            SupCdcEventMapper eventMapper,
            SupRuleMapper ruleMapper,
            SupAlertMapper alertMapper,
            SupWhitelistMapper whitelistMapper,
            ObjectProvider<MessageDispatcher> messageDispatcherProvider,
            SupAlertLevelService levelService,
            CdcOrchestratorService orchestrator,
            SuperviseRuleEngine ruleEngine,
            SuperviseSseBroker sseBroker,
            @Qualifier("fastJobTaskScheduler") ThreadPoolTaskScheduler taskScheduler,
            ObjectMapper objectMapper
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.sourceMapper = sourceMapper;
        this.eventMapper = eventMapper;
        this.ruleMapper = ruleMapper;
        this.alertMapper = alertMapper;
        this.whitelistMapper = whitelistMapper;
        this.messageDispatcherProvider = messageDispatcherProvider;
        this.levelService = levelService;
        this.orchestrator = orchestrator;
        this.ruleEngine = ruleEngine;
        this.sseBroker = sseBroker;
        this.taskScheduler = taskScheduler;
        this.objectMapper = objectMapper;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            ensureSchemaAndSeeds();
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
        notifyExecutor.shutdown();
        try {
            if (!notifyExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                notifyExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            notifyExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 核心流水线入口：统一承接来自 Debezium / PG 触发器 / 跨库快照轮询 / Webhook 的标准化变更事件
     */
    public SupCdcEventEntity onChangeEvent(DataChangeEvent event) {
        if (event == null) return null;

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
            dispatchNotifications(rule, alert);
            broadcastAlertSse(alert);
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
            if (cron == null || cron.isBlank()) continue;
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
        String severityCode = levelService.normalizeLevelCode(rule.getSeverity());
        SupAlertLevelEntity level = levelService.findByCode(severityCode);

        Map<String, Object> ssePayload = new LinkedHashMap<>();
        ssePayload.put("ruleId", rule.getId());
        ssePayload.put("ruleName", rule.getRuleName());
        ssePayload.put("severity", severityCode);
        ssePayload.put("severityName", level != null ? level.getLevelName() : levelService.getDisplayName(severityCode, null));
        ssePayload.put("pkValue", pkValue == null ? "" : pkValue);
        ssePayload.put("resolvedCount", count);
        ssePayload.put("reason", reason);
        ssePayload.put("resolveTime", now.format(DT_FMT));
        sseBroker.broadcast("sup_alert_resolved", ssePayload);

        dispatchResolvedNotifications(rule, level, pkValue, count, reason);
        log.info("监督预警已自动解除：rule={}, pk={}, count={}", rule.getRuleCode(), pkValue == null ? "SQL" : pkValue, count);
        return count;
    }

    private void dispatchResolvedNotifications(
            SupRuleEntity rule,
            SupAlertLevelEntity level,
            String pkValue,
            int count,
            String reason
    ) {
        String title = "[已自动解除] " + rule.getRuleName();
        String content = reason + "（共解除 " + count + " 条未闭环预警）";

        if (Boolean.TRUE.equals(rule.getNotifyInApp())) {
            try {
                MessageDispatcher dispatcher = messageDispatcherProvider.getIfAvailable();
                if (dispatcher != null) {
                    Set<String> targetUsers = levelService.resolveResponsibleUserIds(level);
                    MessageSendRequest.Builder builder = MessageSendRequest.builder()
                            .category(MessageSendRequest.CATEGORY_SUPERVISE)
                            .level(MessageSendRequest.LEVEL_INFO)
                            .title(title)
                            .content(content)
                            .targetRoute("/sup/center")
                            .bizType("SUP_ALERT_RESOLVED")
                            .bizId(rule.getId())
                            .senderName("数据监督");
                    if (!targetUsers.isEmpty()) {
                        builder.recipientUserIds(targetUsers);
                    } else {
                        builder.broadcastAll(true);
                    }
                    dispatcher.dispatch(builder.build());
                }
            } catch (Exception e) {
                log.debug("写入预警自动解除站内消息跳过：{}", e.getMessage());
            }
        }

        Set<String> webhookUrls = new LinkedHashSet<>();
        addIfValidWebhook(webhookUrls, rule.getNotifyWebhookUrl());
        if (level != null) {
            addIfValidWebhook(webhookUrls, level.getNotifyWebhookUrl());
        }
        for (String url : webhookUrls) {
            notifyExecutor.submit(() -> postWebhookResolved(url, rule, pkValue, count, title, content));
        }
    }

    private void postWebhookResolved(
            String url,
            SupRuleEntity rule,
            String pkValue,
            int count,
            String title,
            String content
    ) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("msgtype", "text");
            body.put("text", Map.of("content", title + "\n" + content));
            body.put("resolved", Map.of(
                    "ruleId", rule.getId(),
                    "ruleCode", rule.getRuleCode(),
                    "ruleName", rule.getRuleName(),
                    "pkValue", pkValue == null ? "" : pkValue,
                    "resolvedCount", count,
                    "reason", content
            ));
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            log.info("预警自动解除 Webhook 推送完成：url={}, status={}", url, resp.statusCode());
        } catch (Exception e) {
            log.warn("预警自动解除 Webhook 推送失败：url={}, err={}", url, e.getMessage());
        }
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
        dispatchNotifications(rule, alert);
        broadcastAlertSse(alert);
    }

    private void recordRuleTriggered(SupRuleEntity rule) {
        jdbcTemplate.update(
                "UPDATE sup_rule SET trigger_count = COALESCE(trigger_count, 0) + 1, last_trigger_time = ? WHERE id = ?",
                LocalDateTime.now(), rule.getId()
        );
    }

    private void broadcastAlertSse(SupAlertEntity alert) {
        String code = levelService.normalizeLevelCode(alert.getSeverity());
        SupAlertLevelEntity level = levelService.findByCode(code);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", alert.getId());
        payload.put("ruleName", alert.getRuleName());
        payload.put("severity", code);
        payload.put("severityName", level != null ? level.getLevelName() : levelService.getDisplayName(code, null));
        payload.put("colorHex", level != null ? level.getColorHex() : levelService.getColorHex(code, null));
        payload.put("tableName", alert.getTableName());
        payload.put("opType", alert.getOpType());
        payload.put("pkValue", alert.getPkValue());
        payload.put("title", alert.getTitle());
        payload.put("summary", alert.getSummary());
        payload.put("createTime", alert.getCreateTime().format(DT_FMT));
        sseBroker.broadcast("sup_alert", payload);
    }

    private void dispatchNotifications(SupRuleEntity rule, SupAlertEntity alert) {
        String levelCode = levelService.normalizeLevelCode(alert.getSeverity());
        SupAlertLevelEntity level = levelService.findByCode(levelCode);

        if (Boolean.TRUE.equals(rule.getNotifyInApp())) {
            try {
                MessageDispatcher dispatcher = messageDispatcherProvider.getIfAvailable();
                if (dispatcher != null) {
                    String levelLabel = level != null ? level.getLevelName() : levelService.getDisplayName(levelCode, null);
                    String msgLevel = ("RED".equalsIgnoreCase(levelCode) || "ORANGE".equalsIgnoreCase(levelCode))
                            ? MessageSendRequest.LEVEL_URGENT
                            : MessageSendRequest.LEVEL_WARN;
                    String content = "报警等级：" + levelLabel + "\n"
                            + alert.getSummary() + "\n规则名称：" + alert.getRuleName();
                    Set<String> targetUsers = levelService.resolveResponsibleUserIds(level);
                    String route = (level != null && level.getRoutePath() != null && !level.getRoutePath().isBlank())
                            ? level.getRoutePath()
                            : "/sup/center";
                    MessageSendRequest.Builder builder = MessageSendRequest.builder()
                            .category(MessageSendRequest.CATEGORY_SUPERVISE)
                            .level(msgLevel)
                            .title(alert.getTitle())
                            .content(content)
                            .targetRoute(route)
                            .bizType("SUP_ALERT")
                            .bizId(alert.getId())
                            .senderName("数据监督");
                    if (!targetUsers.isEmpty()) {
                        builder.recipientUserIds(targetUsers);
                    } else {
                        builder.broadcastAll(true);
                    }
                    dispatcher.dispatch(builder.build());
                }
            } catch (Exception e) {
                log.debug("写入预警站内消息跳过：{}", e.getMessage());
            }
        }

        // 合并规则级与等级级专属群机器人 Webhook，自动去重推送
        Set<String> webhookUrls = new LinkedHashSet<>();
        addIfValidWebhook(webhookUrls, rule.getNotifyWebhookUrl());
        if (level != null) {
            addIfValidWebhook(webhookUrls, level.getNotifyWebhookUrl());
        }
        for (String url : webhookUrls) {
            notifyExecutor.submit(() -> postWebhookAlert(url, alert));
        }
    }

    private void addIfValidWebhook(Set<String> urls, String raw) {
        if (raw == null || raw.isBlank()) return;
        String trimmed = raw.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            urls.add(trimmed);
        }
    }

    private void postWebhookAlert(String url, SupAlertEntity alert) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("msgtype", "text");
            body.put("text", Map.of("content", alert.getTitle() + "\n" + alert.getSummary()));
            body.put("alert", Map.of(
                    "id", alert.getId(),
                    "ruleCode", alert.getRuleCode(),
                    "ruleName", alert.getRuleName(),
                    "severity", alert.getSeverity(),
                    "tableName", alert.getTableName(),
                    "opType", alert.getOpType(),
                    "pkValue", alert.getPkValue(),
                    "summary", alert.getSummary()
            ));
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            log.info("预警 Webhook 推送完成：url={}, status={}", url, resp.statusCode());
        } catch (Exception e) {
            log.warn("预警 Webhook 推送失败：url={}, err={}", url, e.getMessage());
        }
    }

    private boolean isWhitelisted(String ruleId, String pkValue) {
        if (ruleId == null || pkValue == null || pkValue.isBlank()) return false;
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
        if (mins <= 0) return false;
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
        if (obj == null) return "{}";
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }

    /** 幂等建表 + 演示采集源/规则 + 菜单自动初始化 */
    private void ensureSchemaAndSeeds() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sup_cdc_source (
                    id                VARCHAR(32)  PRIMARY KEY,
                    source_code       VARCHAR(64)  NOT NULL,
                    source_name       VARCHAR(128) NOT NULL,
                    ds_id             VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT',
                    db_type           VARCHAR(32)  NOT NULL DEFAULT 'POSTGRESQL',
                    schema_name       VARCHAR(128) DEFAULT 'slim_admin',
                    table_name        VARCHAR(128) NOT NULL,
                    pk_column         VARCHAR(64)  NOT NULL DEFAULT 'id',
                    capture_mode      VARCHAR(32)  NOT NULL DEFAULT 'PG_TRIGGER',
                    poll_interval_sec INTEGER      NOT NULL DEFAULT 5,
                    webhook_secret    VARCHAR(128) DEFAULT '',
                    enabled           BOOLEAN      NOT NULL DEFAULT FALSE,
                    run_status        VARCHAR(32)  NOT NULL DEFAULT 'STOPPED',
                    last_error        TEXT         DEFAULT '',
                    last_event_time   TIMESTAMP,
                    total_events      BIGINT       NOT NULL DEFAULT 0,
                    remark            VARCHAR(500) DEFAULT '',
                    create_by         VARCHAR(64),
                    update_by         VARCHAR(64),
                    create_time       TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    update_time       TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    deleted           SMALLINT     NOT NULL DEFAULT 0
                )
                """);
        jdbcTemplate.execute("CREATE UNIQUE INDEX IF NOT EXISTS uk_sup_cdc_source_code_active ON sup_cdc_source (source_code) WHERE deleted = 0");

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sup_cdc_trigger_queue (
                    seq_id      BIGSERIAL    PRIMARY KEY,
                    source_id   VARCHAR(32)  NOT NULL,
                    schema_name VARCHAR(128) DEFAULT '',
                    table_name  VARCHAR(128) NOT NULL,
                    op_type     VARCHAR(16)  NOT NULL,
                    before_json TEXT,
                    after_json  TEXT,
                    event_time  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sup_cdc_event (
                    id                 VARCHAR(32)  PRIMARY KEY,
                    source_id          VARCHAR(32)  NOT NULL,
                    source_code        VARCHAR(64)  NOT NULL,
                    table_name         VARCHAR(128) NOT NULL,
                    capture_mode       VARCHAR(32)  NOT NULL,
                    op_type            VARCHAR(16)  NOT NULL,
                    pk_value           VARCHAR(128) DEFAULT '',
                    before_json        TEXT         DEFAULT '{}',
                    after_json         TEXT         DEFAULT '{}',
                    changed_fields     TEXT         DEFAULT '[]',
                    diff_json          TEXT         DEFAULT '[]',
                    matched_rule_count INTEGER      NOT NULL DEFAULT 0,
                    event_time         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_sup_cdc_event_src_time ON sup_cdc_event (source_id, event_time DESC)");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_sup_cdc_event_time ON sup_cdc_event (event_time DESC)");

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sup_rule (
                    id                 VARCHAR(32)  PRIMARY KEY,
                    rule_code          VARCHAR(64)  NOT NULL,
                    rule_name          VARCHAR(128) NOT NULL,
                    rule_type          VARCHAR(32)  NOT NULL DEFAULT 'CDC_CONDITION',
                    source_id          VARCHAR(32)  DEFAULT '',
                    ds_id              VARCHAR(64)  DEFAULT 'DEFAULT',
                    op_types           VARCHAR(64)  DEFAULT 'INSERT,UPDATE,DELETE',
                    config_json        TEXT         NOT NULL DEFAULT '{}',
                    severity           VARCHAR(16)  NOT NULL DEFAULT 'WARN',
                    silence_minutes    INTEGER      NOT NULL DEFAULT 5,
                    message_template   VARCHAR(500) DEFAULT '',
                    notify_in_app      BOOLEAN      NOT NULL DEFAULT TRUE,
                    notify_webhook_url VARCHAR(500) DEFAULT '',
                    cron_expression    VARCHAR(64)  DEFAULT '',
                    auto_resolve       BOOLEAN      NOT NULL DEFAULT FALSE,
                    resolve_expr       TEXT         DEFAULT '',
                    enabled            BOOLEAN      NOT NULL DEFAULT TRUE,
                    last_trigger_time  TIMESTAMP,
                    trigger_count      BIGINT       NOT NULL DEFAULT 0,
                    remark             VARCHAR(500) DEFAULT '',
                    create_by          VARCHAR(64),
                    update_by          VARCHAR(64),
                    create_time        TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    update_time        TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    deleted            SMALLINT     NOT NULL DEFAULT 0
                )
                """);
        jdbcTemplate.execute("CREATE UNIQUE INDEX IF NOT EXISTS uk_sup_rule_code_active ON sup_rule (rule_code) WHERE deleted = 0");
        jdbcTemplate.execute("ALTER TABLE sup_rule ADD COLUMN IF NOT EXISTS auto_resolve BOOLEAN NOT NULL DEFAULT FALSE");
        jdbcTemplate.execute("ALTER TABLE sup_rule ADD COLUMN IF NOT EXISTS resolve_expr TEXT DEFAULT ''");

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sup_alert (
                    id              VARCHAR(32)  PRIMARY KEY,
                    rule_id         VARCHAR(32)  NOT NULL,
                    rule_code       VARCHAR(64)  NOT NULL,
                    rule_name       VARCHAR(128) NOT NULL,
                    source_code     VARCHAR(64)  DEFAULT '',
                    table_name      VARCHAR(128) DEFAULT '',
                    event_id        VARCHAR(32)  DEFAULT '',
                    op_type         VARCHAR(16)  DEFAULT '',
                    pk_value        VARCHAR(128) DEFAULT '',
                    severity        VARCHAR(16)  NOT NULL DEFAULT 'WARN',
                    title           VARCHAR(256) NOT NULL,
                    summary         VARCHAR(1000) DEFAULT '',
                    before_json     TEXT         DEFAULT '{}',
                    after_json      TEXT         DEFAULT '{}',
                    diff_json       TEXT         DEFAULT '[]',
                    hit_trace_json  TEXT         DEFAULT '[]',
                    status          VARCHAR(16)  NOT NULL DEFAULT 'OPEN',
                    handler_user_id VARCHAR(32)  DEFAULT '',
                    handler_name    VARCHAR(64)  DEFAULT '',
                    handle_note     VARCHAR(500) DEFAULT '',
                    handle_time     TIMESTAMP,
                    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_sup_alert_status_time ON sup_alert (status, create_time DESC)");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_sup_alert_rule_time ON sup_alert (rule_id, create_time DESC)");

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sup_whitelist (
                    id          VARCHAR(32)  PRIMARY KEY,
                    rule_id     VARCHAR(32)  NOT NULL,
                    pk_value    VARCHAR(128) NOT NULL,
                    reason      VARCHAR(300) DEFAULT '',
                    expire_time TIMESTAMP,
                    create_by   VARCHAR(64)  DEFAULT '',
                    create_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_sup_whitelist_rule_pk ON sup_whitelist (rule_id, pk_value)");

        // 四色报警等级配置表（红/橙/黄/蓝内置四级 + 支持扩展自定义等级与分管责任人策略）
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sup_alert_level (
                    id                      VARCHAR(32)  PRIMARY KEY,
                    level_code              VARCHAR(32)  NOT NULL,
                    level_name              VARCHAR(64)  NOT NULL,
                    color_hex               VARCHAR(16)  NOT NULL DEFAULT '#2563eb',
                    tag_type                VARCHAR(16)  NOT NULL DEFAULT 'primary',
                    sort_no                 INTEGER      NOT NULL DEFAULT 1,
                    default_silence_minutes INTEGER      NOT NULL DEFAULT 5,
                    sla_minutes             INTEGER      NOT NULL DEFAULT 240,
                    notify_in_app           BOOLEAN      NOT NULL DEFAULT TRUE,
                    notify_webhook_url      VARCHAR(500) DEFAULT '',
                    handler_role_ids        TEXT         DEFAULT '[]',
                    handler_user_ids        TEXT         DEFAULT '[]',
                    route_path              VARCHAR(128) DEFAULT '',
                    description             VARCHAR(500) DEFAULT '',
                    builtin                 BOOLEAN      NOT NULL DEFAULT FALSE,
                    enabled                 BOOLEAN      NOT NULL DEFAULT TRUE,
                    create_by               VARCHAR(64),
                    update_by               VARCHAR(64),
                    create_time             TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    update_time             TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    deleted                 SMALLINT     NOT NULL DEFAULT 0
                )
                """);
        jdbcTemplate.execute("CREATE UNIQUE INDEX IF NOT EXISTS uk_sup_alert_level_code_active ON sup_alert_level (level_code) WHERE deleted = 0");
        jdbcTemplate.execute("""
                INSERT INTO sup_alert_level (id, level_code, level_name, color_hex, tag_type, sort_no, default_silence_minutes, sla_minutes, notify_in_app, notify_webhook_url, handler_role_ids, handler_user_ids, route_path, description, builtin, enabled, create_by) VALUES
                ('sup_lvl_red',    'RED',    '红色预警', '#dc2626', 'danger',  1, 3,  60,   TRUE,  '', '[]', '[]', '/sup/alerts/RED',    '特大/严重风险，需最高优先级紧急响应与闭环处置', TRUE, TRUE, 'admin'),
                ('sup_lvl_orange', 'ORANGE', '橙色预警', '#ea580c', 'warning', 2, 5,  240,  TRUE,  '', '[]', '[]', '/sup/alerts/ORANGE', '高风险异常变动，需当日快速核查并反馈整改结果', TRUE, TRUE, 'admin'),
                ('sup_lvl_yellow', 'YELLOW', '黄色预警', '#ca8a04', 'warning', 3, 15, 1440, TRUE,  '', '[]', '[]', '/sup/alerts/YELLOW', '中风险常规预警，需在 24 小时内完成核验与处置', TRUE, TRUE, 'admin'),
                ('sup_lvl_blue',   'BLUE',   '蓝色预警', '#2563eb', 'primary', 4, 30, 4320, FALSE, '', '[]', '[]', '/sup/alerts/BLUE',   '低风险提示关注，可按周期批量复核归档',       TRUE, TRUE, 'admin')
                ON CONFLICT (id) DO NOTHING
                """);

        // 预置 2 个演示采集源（默认停止，界面一键启停）
        jdbcTemplate.execute("""
                INSERT INTO sup_cdc_source (id, source_code, source_name, ds_id, db_type, schema_name, table_name, pk_column, capture_mode, poll_interval_sec, webhook_secret, enabled, run_status, remark, create_by) VALUES
                ('sup_src_user',   'cdc_sys_user',   '用户档案实时监听', 'DEFAULT', 'POSTGRESQL', 'slim_admin', 'sys_user',   'id', 'PG_TRIGGER',       5, 'fa-cdc-user-demo',   FALSE, 'STOPPED', '基于触发器队列捕获用户表增删改及字段前后快照，开箱即用无需重启数据库', 'admin'),
                ('sup_src_config', 'cdc_sys_config', '系统参数跨库快照监听', 'DEFAULT', 'POSTGRESQL', 'slim_admin', 'sys_config', 'id', 'SNAPSHOT_POLLING', 5, 'fa-cdc-config-demo', FALSE, 'STOPPED', '基于跨库快照轮询对比捕获参数变动，支持任意只读关系型数据库', 'admin')
                ON CONFLICT (id) DO NOTHING
                """);

        // 预置 4 条典型规则（覆盖 4 种规则模式与四色等级）
        jdbcTemplate.execute("""
                INSERT INTO sup_rule (id, rule_code, rule_name, rule_type, source_id, ds_id, op_types, config_json, severity, silence_minutes, message_template, notify_in_app, cron_expression, enabled, remark, create_by) VALUES
                ('sup_rule_1', 'rule_user_status_org', '用户停用或机构调动预警', 'CDC_CONDITION', 'sup_src_user', 'DEFAULT', 'UPDATE',
                 '{"logic":"OR","conditions":[{"field":"disabled","operator":"FROM_TO","fromValue":"false","value":"true"},{"field":"org_code","operator":"CHANGED","value":""}]}',
                 'ORANGE', 5, '账号 ${after.username}（${after.real_name}）发生敏感资料变动，涉及字段：${changedFields}', TRUE, '', TRUE, '监测账号被禁用或归属机构变更', 'admin'),
                ('sup_rule_2', 'rule_config_expr', '核心参数值篡改预警（表达式）', 'CDC_EXPR', 'sup_src_config', 'DEFAULT', 'UPDATE,DELETE',
                 '{"expression":"op == ''DELETE'' || (#changed(''config_value'') && after[''config_key''] != null)"}',
                 'RED', 3, '系统参数 ${after.config_key} 发生高敏变更（${op}），变更字段：${changedFields}', TRUE, '', TRUE, '安全沙箱表达式示例：监控参数值被修改或删除', 'admin'),
                ('sup_rule_3', 'rule_user_burst_mod', '短时高频批量删改用户预警（时间窗）', 'CDC_WINDOW', 'sup_src_user', 'DEFAULT', 'UPDATE,DELETE',
                 '{"windowSeconds":300,"thresholdCount":5,"groupByField":""}',
                 'RED', 10, '检测到 5 分钟内用户资料连续变更达到阈值，请关注是否存在批量误操作', TRUE, '', TRUE, '滑动时间窗 CEP 示例：防批量删改', 'admin'),
                ('sup_rule_4', 'rule_sql_login_fail', '近一小时高频登录失败巡检', 'SQL_SCHEDULE', '', 'DEFAULT', '',
                 '{"sql":"SELECT username, ip_addr, COUNT(1) AS fail_cnt FROM sys_login_log WHERE status = 0 AND login_time >= NOW() - INTERVAL ''1 hour'' GROUP BY username, ip_addr HAVING COUNT(1) >= 5","thresholdMode":"ROW_COUNT_GT","thresholdValue":0}',
                 'YELLOW', 15, '定时巡检发现近 1 小时存在高频登录失败异常账号，请核查安全日志', TRUE, '0 */15 * * * ?', FALSE, '定时只读 SQL 巡检示例（默认关闭，可手动立即巡检或按需开启）', 'admin')
                ON CONFLICT (id) DO NOTHING
                """);

        // 历史三级编码平滑升级到四色体系
        jdbcTemplate.execute("UPDATE sup_rule  SET severity = 'RED'    WHERE severity = 'CRITICAL'");
        jdbcTemplate.execute("UPDATE sup_rule  SET severity = 'ORANGE' WHERE severity = 'WARN'");
        jdbcTemplate.execute("UPDATE sup_rule  SET severity = 'BLUE'   WHERE severity = 'INFO'");
        jdbcTemplate.execute("UPDATE sup_alert SET severity = 'RED'    WHERE severity = 'CRITICAL'");
        jdbcTemplate.execute("UPDATE sup_alert SET severity = 'ORANGE' WHERE severity = 'WARN'");
        jdbcTemplate.execute("UPDATE sup_alert SET severity = 'BLUE'   WHERE severity = 'INFO'");

        // 清理早期 7031 编号冲突残留及已收口的冗余分色预警独立菜单（统一收归至「预警台账」顶部四色切换栏）
        jdbcTemplate.execute("DELETE FROM sys_role_menu WHERE menu_id = '7031' AND EXISTS (SELECT 1 FROM sys_menu WHERE id = '7031' AND perm_code = 'sup:cdc:edit')");
        jdbcTemplate.execute("DELETE FROM sys_menu WHERE id = '7031' AND perm_code = 'sup:cdc:edit'");
        jdbcTemplate.execute("DELETE FROM sys_role_menu WHERE menu_id IN (SELECT id FROM sys_menu WHERE parent_id = '1100' AND (id IN ('1104', '1105', '1106', '1107') OR path LIKE '/sup/alerts/%'))");
        jdbcTemplate.execute("DELETE FROM sys_menu WHERE parent_id = '1100' AND (id IN ('1104', '1105', '1106', '1107') OR path LIKE '/sup/alerts/%')");
        jdbcTemplate.execute("""
                INSERT INTO sys_menu (id, module_code, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled) VALUES
                ('1100',  'admin', '0',    'M', '数据监督',   '/sup',        'Aim',        '',                 6, TRUE, FALSE),
                ('1101',  'admin', '1100', 'C', '预警台账',   '/sup/center', 'Bell',       'sup:alert:list',   1, TRUE, FALSE),
                ('1108',  'admin', '1100', 'C', '报警等级',   '/sup/level',  'Flag',       'sup:level:list',   2, TRUE, FALSE),
                ('1102',  'admin', '1100', 'C', '监督规则',   '/sup/rule',   'SetUp',      'sup:rule:list',    3, TRUE, FALSE),
                ('1103',  'admin', '1100', 'C', 'CDC 采集源', '/sup/cdc',    'Connection', 'sup:cdc:list',     4, TRUE, FALSE),
                ('11011', 'admin', '1101', 'F', '预警处置',   '',            '',           'sup:alert:handle', 1, TRUE, FALSE),
                ('11081', 'admin', '1108', 'F', '等级管理',   '',            '',           'sup:level:edit',   1, TRUE, FALSE),
                ('11021', 'admin', '1102', 'F', '规则管理',   '',            '',           'sup:rule:edit',    1, TRUE, FALSE),
                ('11031', 'admin', '1103', 'F', '采集源管理', '',            '',           'sup:cdc:edit',     1, TRUE, FALSE)
                ON CONFLICT (id) DO NOTHING
                """);
        jdbcTemplate.execute("UPDATE sys_menu SET sort_no = 2 WHERE id = '1108'");
        jdbcTemplate.execute("UPDATE sys_menu SET sort_no = 3 WHERE id = '1102'");
        jdbcTemplate.execute("UPDATE sys_menu SET sort_no = 4 WHERE id = '1103'");
        jdbcTemplate.execute("""
                INSERT INTO sys_role_menu (role_id, menu_id)
                SELECT '1', id FROM sys_menu WHERE id IN ('1100', '1101', '1108', '1102', '1103', '11011', '11081', '11021', '11031')
                ON CONFLICT (role_id, menu_id) DO NOTHING
                """);
    }
}
