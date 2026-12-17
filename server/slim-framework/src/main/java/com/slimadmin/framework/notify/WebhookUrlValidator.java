package com.slimadmin.framework.notify;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * Webhook 回调地址合法性与基础 SSRF 防护校验器
 */
public final class WebhookUrlValidator {

    private WebhookUrlValidator() {
    }

    /**
     * 校验 Webhook URL 是否允许出站请求（禁止非 HTTP(S)、回环、链路本地、云元数据及畸形数字 IP 编码）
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
        String lowerHost = unwrapIpv6Brackets(host.toLowerCase(Locale.ROOT));
        if ("localhost".equals(lowerHost)
                || lowerHost.endsWith(".localhost")
                || "metadata.google.internal".equals(lowerHost)
                || "metadata".equals(lowerHost)
                || "0.0.0.0".equals(lowerHost)
                || "::1".equals(lowerHost)) {
            return false;
        }
        if (isNonStandardNumericIp(lowerHost)) {
            return false;
        }
        if (isIpLiteral(lowerHost)) {
            try {
                InetAddress addr = InetAddress.getByName(lowerHost);
                return !isForbiddenAddress(addr);
            } catch (Exception ex) {
                return false;
            }
        }
        // 对常规域名在可解析时校验其解析结果，避免 DNS 指向本机回环或云元数据地址
        try {
            InetAddress[] resolved = InetAddress.getAllByName(lowerHost);
            for (InetAddress addr : resolved) {
                if (isForbiddenAddress(addr)) {
                    return false;
                }
            }
        } catch (UnknownHostException ignored) {
            // 离线环境或延迟解析域名不阻断静态校验
        } catch (Exception ex) {
            return false;
        }
        return true;
    }

    private static boolean isForbiddenAddress(InetAddress addr) {
        return addr.isLoopbackAddress()
                || addr.isLinkLocalAddress()
                || addr.isAnyLocalAddress()
                || addr.isMulticastAddress();
    }

    private static String unwrapIpv6Brackets(String host) {
        if (host.startsWith("[") && host.endsWith("]") && host.length() > 2) {
            return host.substring(1, host.length() - 1);
        }
        return host;
    }

    private static boolean isIpLiteral(String host) {
        return host.matches("^[0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+$") || host.contains(":");
    }

    /**
     * 拦截十六进制、纯十进制整数或前导零八进制 IPv4 绕过写法（如 0x7f000001 / 2130706433 / 0177.0.0.1）
     */
    private static boolean isNonStandardNumericIp(String host) {
        if (host.matches("^(0x[0-9a-f]+|[0-9]+)$")) {
            return true;
        }
        if (host.matches("^[0-9a-fx.]+$") && host.contains(".")) {
            String[] parts = host.split("\\.", -1);
            if (parts.length != 4) {
                return true;
            }
            for (String p : parts) {
                if (p.isEmpty() || p.startsWith("0x") || (p.length() > 1 && p.startsWith("0"))
                        || !p.matches("^[0-9]+$")) {
                    return true;
                }
            }
        }
        return false;
    }
}
