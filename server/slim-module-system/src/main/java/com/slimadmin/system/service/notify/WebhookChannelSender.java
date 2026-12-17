package com.slimadmin.system.service.notify;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.framework.crypto.SecretCryptoUtil;
import com.slimadmin.framework.notify.MessageSendRequest;
import com.slimadmin.framework.notify.WebhookUrlValidator;
import com.slimadmin.system.domain.SysNotifyChannelEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 通用 HTTP 回调通道发送器（用于对接内部业务系统或自定义接收端）
 */
@Component
@RequiredArgsConstructor
public class WebhookChannelSender implements NotifyChannelSender {

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Override
    public boolean supports(String channelType) {
        return TYPE_WEBHOOK.equalsIgnoreCase(channelType);
    }

    @Override
    public SendOutcome send(SysNotifyChannelEntity channel, MessageSendRequest request, List<SysUserEntity> recipients) {
        try {
            Map<String, Object> cfg = parseConfig(channel.getConfigJson());
            String url = cfg.get("url") == null ? "" : String.valueOf(cfg.get("url")).trim();
            if (!(url.startsWith("http://") || url.startsWith("https://"))) {
                return SendOutcome.fail("回调地址未配置或格式不正确");
            }
            if (!WebhookUrlValidator.isSafeWebhookUrl(url)) {
                return SendOutcome.fail("回调地址不安全，已拦截本机回环或元数据地址");
            }
            String secretRaw = cfg.get("secret") == null ? "" : String.valueOf(cfg.get("secret")).trim();
            String secret = secretRaw.isEmpty() ? "" : SecretCryptoUtil.decrypt(secretRaw);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("category", request.category());
            payload.put("level", request.level());
            payload.put("title", request.title());
            payload.put("content", request.content());
            payload.put("bizType", request.bizType());
            payload.put("bizId", request.bizId());
            payload.put("targetRoute", request.targetRoute());
            payload.put("senderName", request.senderName());
            payload.put("recipients", recipients.stream().map(SysUserEntity::getUsername).toList());

            String bodyJson = objectMapper.writeValueAsString(payload);
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(bodyJson, StandardCharsets.UTF_8));
            if (!secret.isEmpty()) {
                builder.header("X-Notify-Signature", hmacSha256Hex(secret, bodyJson));
            }

            HttpResponse<String> resp = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                return SendOutcome.ok(recipients.size());
            }
            return SendOutcome.fail("回调响应异常（状态码 " + resp.statusCode() + "）");
        } catch (Exception e) {
            return SendOutcome.fail("回调推送失败：" + e.getMessage());
        }
    }

    private Map<String, Object> parseConfig(String raw) {
        if (raw == null || raw.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(raw, new TypeReference<>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }

    private String hmacSha256Hex(String secret, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
