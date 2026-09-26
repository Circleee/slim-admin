package com.slimadmin.auth.external;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 外部认证扩展配置（默认全部关闭，生产对接时在 application-prod.yml 开启对应渠道）
 */
@Data
@Component
@ConfigurationProperties(prefix = "slimadmin.auth.external")
public class ExternalAuthProperties {

    private SsoConfig sso = new SsoConfig();

    @Data
    public static class SsoConfig {
        /** 是否开启企业门户 HMAC-SHA256 票据单点登录 */
        private boolean enabled = false;
        /** 登录页展示名称 */
        private String displayName = "企业门户 SSO";
        /** 企业门户统一登录跳转地址（选填，支持 {state} / {redirectUri} 占位符） */
        private String authorizeUrl = "";
        /** 与企业门户约定的 HMAC-SHA256 共享密钥（开启时必填） */
        private String secret = "";
        /** 票据有效期（秒），默认 5 分钟 */
        private long ttlSeconds = 300;
    }
}
