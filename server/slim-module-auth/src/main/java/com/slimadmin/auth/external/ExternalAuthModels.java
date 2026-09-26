package com.slimadmin.auth.external;

import java.util.Map;

/**
 * 外部统一认证扩展点的数据模型定义（SSO / OAuth2 / 企微 / 钉钉 / LDAP 通用契约）
 */
public final class ExternalAuthModels {

    private ExternalAuthModels() {}

    /**
     * 外部认证前端提交参数（不同 Provider 按需读取 code / ticket / username+password / extra）
     */
    public record ExternalAuthRequest(
            String code,
            String ticket,
            String username,
            String password,
            String state,
            String redirectUri,
            Map<String, String> extra
    ) {}

    /**
     * 外部认证通过后解析出的统一主体身份（用于与本地 sys_user 映射）
     */
    public record ExternalAuthPrincipal(
            String providerCode,
            String externalId,
            String username,
            String employeeNo,
            String phone,
            String displayName
    ) {}

    /**
     * 暴露给登录页展示的已启用外部认证提供方元数据
     */
    public record ExternalProviderMeta(
            String code,
            String name,
            String icon,
            boolean hasAuthorizeUrl
    ) {}
}
