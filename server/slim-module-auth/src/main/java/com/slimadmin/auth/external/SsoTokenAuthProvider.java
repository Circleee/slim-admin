package com.slimadmin.auth.external;

import com.slimadmin.auth.external.ExternalAuthModels.ExternalAuthPrincipal;
import com.slimadmin.auth.external.ExternalAuthModels.ExternalAuthRequest;
import com.slimadmin.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 内置外部认证参考实现：企业门户 HMAC-SHA256 签名票据 SSO
 * <p>
 * 票据格式：{@code base64Url(username|epochSeconds).hex(hmacSha256(payload, secret))}
 * 默认关闭（slimadmin.auth.external.sso.enabled=false），开启并配置 secret 后可直接与企业门户单点打通。
 */
@Component
@RequiredArgsConstructor
public class SsoTokenAuthProvider implements ExternalAuthProvider {

    public static final String CODE = "sso";

    private final ExternalAuthProperties properties;

    @Override
    public String getProviderCode() {
        return CODE;
    }

    @Override
    public String getDisplayName() {
        String name = properties.getSso().getDisplayName();
        return (name == null || name.isBlank()) ? "企业门户 SSO" : name;
    }

    @Override
    public String getIcon() {
        return "Key";
    }

    @Override
    public boolean isEnabled() {
        return properties.getSso().isEnabled();
    }

    @Override
    public String buildAuthorizeUrl(String state, String redirectUri) {
        String tpl = properties.getSso().getAuthorizeUrl();
        if (tpl == null || tpl.isBlank()) return "";
        String encState = URLEncoder.encode(state == null ? "" : state, StandardCharsets.UTF_8);
        String encRedirect = URLEncoder.encode(redirectUri == null ? "" : redirectUri, StandardCharsets.UTF_8);
        return tpl.replace("{state}", encState).replace("{redirectUri}", encRedirect);
    }

    @Override
    public ExternalAuthPrincipal authenticate(ExternalAuthRequest request) {
        String secret = properties.getSso().getSecret();
        if (secret == null || secret.isBlank()) {
            throw new BusinessException(500, "SSO 共享密钥尚未配置（slimadmin.auth.external.sso.secret）");
        }
        String ticket = request == null ? null : request.ticket();
        if (ticket == null || !ticket.contains(".")) {
            throw new BusinessException(400, "无效的 SSO 登录票据");
        }
        int dot = ticket.lastIndexOf('.');
        String payloadB64 = ticket.substring(0, dot);
        String providedSig = ticket.substring(dot + 1);
        String expectedSig = hmacHex(payloadB64, secret);
        if (!MessageDigest.isEqual(
                providedSig.toLowerCase().getBytes(StandardCharsets.UTF_8),
                expectedSig.getBytes(StandardCharsets.UTF_8)
        )) {
            throw new BusinessException(401, "SSO 票据签名校验失败");
        }

        String rawPayload;
        try {
            rawPayload = new String(Base64.getUrlDecoder().decode(payloadB64), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(400, "SSO 票据载荷格式非法");
        }
        String[] parts = rawPayload.split("\\|", -1);
        if (parts.length < 2 || parts[0].isBlank()) {
            throw new BusinessException(400, "SSO 票据缺少用户标识或时间戳");
        }
        long issuedAt;
        try {
            issuedAt = Long.parseLong(parts[1].trim());
        } catch (NumberFormatException e) {
            throw new BusinessException(400, "SSO 票据时间戳格式错误");
        }
        long ttl = Math.max(30, properties.getSso().getTtlSeconds());
        long diff = Math.abs(Instant.now().getEpochSecond() - issuedAt);
        if (diff > ttl) {
            throw new BusinessException(401, "SSO 登录票据已过期，请从门户重新进入");
        }
        String principalId = parts[0].trim();
        return new ExternalAuthPrincipal(CODE, principalId, principalId, principalId, "", principalId);
    }

    public static String signTicket(String username, long epochSeconds, String secret) {
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString((username + "|" + epochSeconds).getBytes(StandardCharsets.UTF_8));
        return payload + "." + hmacHex(payload, secret);
    }

    private static String hmacHex(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 计算失败", e);
        }
    }
}
