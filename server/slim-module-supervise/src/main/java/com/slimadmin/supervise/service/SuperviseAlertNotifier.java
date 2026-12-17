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

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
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
        Thread t = new Thread(r, "slim-sup-notify");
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
        payload.put("title", safeStr(alert.getTitle()));
        payload.put("summary", safeStr(alert.getSummary()));
        payload.put("createTime", alert.getCreateTime() == null ? "" : alert.getCreateTime().format(DT_FMT));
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
        if (!isSafeWebhookUrl(trimmed)) {
            log.warn("已拦截不安全的 Webhook 地址（禁止本机回环或元数据地址）：url={}", trimmed);
            return;
        }
        urls.add(trimmed);
    }

    /**
     * 校验 Webhook URL 合法性与基本 SSRF 防护（禁止回环地址、链路本地与云元数据端点）
     */
    public static boolean isSafeWebhookUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        URI uri;
        try {
            uri = URI.create(raw.trim());
        } catch (IllegalArgumentException ex) {
            return false;
        }
        String scheme = uri.getScheme();
        if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
            return false;
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return false;
        }
        String lowerHost = host.toLowerCase(Locale.ROOT);
        if ("localhost".equals(lowerHost)
                || lowerHost.endsWith(".localhost")
                || "metadata.google.internal".equals(lowerHost)
                || "metadata".equals(lowerHost)
                || "0.0.0.0".equals(lowerHost)
                || "::1".equals(lowerHost)
                || "[::1]".equals(lowerHost)) {
            return false;
        }
        // 对字面量 IP 立即校验，不依赖外部 DNS（禁止回环、链路本地 169.254.0.0/16 与任意未指定地址）
        if (isIpLiteral(lowerHost)) {
            try {
                InetAddress addr = InetAddress.getByName(lowerHost);
                if (addr.isLoopbackAddress() || addr.isLinkLocalAddress() || addr.isAnyLocalAddress()
                        || addr.isMulticastAddress()) {
                    return false;
                }
            } catch (Exception ex) {
                return false;
            }
        }
        return true;
    }

    private static boolean isIpLiteral(String host) {
        String clean = host.startsWith("[") && host.endsWith("]")
                ? host.substring(1, host.length() - 1)
                : host;
        return clean.matches("^[0-9.]+$") || clean.contains(":");
    }

    public static Map<String, Object> buildAlertWebhookBody(SupAlertEntity alert) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msgtype", "text");
        body.put("text", Map.of("content", safeStr(alert.getTitle()) + "\n" + safeStr(alert.getSummary())));

        Map<String, Object> alertData = new LinkedHashMap<>();
        alertData.put("id", safeStr(alert.getId()));
        alertData.put("ruleCode", safeStr(alert.getRuleCode()));
        alertData.put("ruleName", safeStr(alert.getRuleName()));
        alertData.put("severity", safeStr(alert.getSeverity()));
        alertData.put("tableName", safeStr(alert.getTableName()));
        alertData.put("opType", safeStr(alert.getOpType()));
        alertData.put("pkValue", safeStr(alert.getPkValue()));
        alertData.put("summary", safeStr(alert.getSummary()));
        body.put("alert", alertData);
        return body;
    }

    public static Map<String, Object> buildResolvedWebhookBody(
            SupRuleEntity rule,
            String pkValue,
            int count,
            String title,
            String content
    ) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msgtype", "text");
        body.put("text", Map.of("content", safeStr(title) + "\n" + safeStr(content)));

        Map<String, Object> resolved = new LinkedHashMap<>();
        resolved.put("ruleId", safeStr(rule.getId()));
        resolved.put("ruleCode", safeStr(rule.getRuleCode()));
        resolved.put("ruleName", safeStr(rule.getRuleName()));
        resolved.put("pkValue", safeStr(pkValue));
        resolved.put("resolvedCount", count);
        resolved.put("reason", safeStr(content));
        body.put("resolved", resolved);
        return body;
    }

    private static String safeStr(String s) {
        return s == null ? "" : s;
    }

    private void postWebhookAlert(String url, SupAlertEntity alert) {
        try {
            Map<String, Object> body = buildAlertWebhookBody(alert);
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
            Map<String, Object> body = buildResolvedWebhookBody(rule, pkValue, count, title, content);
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
