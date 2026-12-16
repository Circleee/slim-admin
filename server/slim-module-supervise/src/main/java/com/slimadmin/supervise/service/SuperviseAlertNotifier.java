package com.slimadmin.supervise.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.framework.notify.MessageDispatcher;
import com.slimadmin.framework.notify.MessageSendRequest;
import com.slimadmin.supervise.domain.SupAlertEntity;
import com.slimadmin.supervise.domain.SupAlertLevelEntity;
import com.slimadmin.supervise.domain.SupRuleEntity;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 监督预警实时广播与通知分发器（负责 SSE 推送、站内消息投递与异步 Webhook 推送）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SuperviseAlertNotifier {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ObjectProvider<MessageDispatcher> messageDispatcherProvider;
    private final SupAlertLevelService levelService;
    private final SuperviseSseBroker sseBroker;
    private final ObjectMapper objectMapper;

    private final ExecutorService notifyExecutor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "fa-sup-notify");
        t.setDaemon(true);
        return t;
    });
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @PreDestroy
    public void shutdown() {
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

    public void notifyAlertCreated(SupRuleEntity rule, SupAlertEntity alert) {
        dispatchNotifications(rule, alert);
        broadcastAlertSse(alert);
    }

    public void notifyAlertsResolved(
            SupRuleEntity rule,
            String pkValue,
            int count,
            String reason,
            LocalDateTime resolveTime
    ) {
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
        ssePayload.put("resolveTime", resolveTime.format(DT_FMT));
        sseBroker.broadcast("sup_alert_resolved", ssePayload);

        dispatchResolvedNotifications(rule, level, pkValue, count, reason);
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

        Set<String> webhookUrls = new LinkedHashSet<>();
        addIfValidWebhook(webhookUrls, rule.getNotifyWebhookUrl());
        if (level != null) {
            addIfValidWebhook(webhookUrls, level.getNotifyWebhookUrl());
        }
        for (String url : webhookUrls) {
            notifyExecutor.submit(() -> postWebhookAlert(url, alert));
        }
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

    private void addIfValidWebhook(Set<String> urls, String raw) {
        if (raw == null || raw.isBlank()) {
            return;
        }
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
}
