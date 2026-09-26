package com.slimadmin.auth.external;

import com.slimadmin.auth.external.ExternalAuthModels.ExternalAuthPrincipal;
import com.slimadmin.auth.external.ExternalAuthModels.ExternalAuthRequest;

/**
 * 外部认证提供方扩展接口（SPI）：
 * 业务方只需实现此接口并注册为 Spring Bean，即可自动接入登录页与 /user/auth/external/{provider} 认证链路，
 * 无需修改主认证流程（支持企业门户 SSO、OAuth2/OIDC、企微、钉钉、LDAP 等）。
 */
public interface ExternalAuthProvider {

    /** 唯一编码（如 sso / wecom / dingtalk / ldap / oauth2） */
    String getProviderCode();

    /** 登录页展示名称（如 企业门户 SSO / 企业微信扫码） */
    String getDisplayName();

    /** 登录页图标标识（对应前端 Element Plus 图标名，如 Connection / Key / ChatDotRound） */
    default String getIcon() {
        return "Connection";
    }

    /** 是否启用（默认 false，通过配置显式开启） */
    boolean isEnabled();

    /**
     * 构建第三方跳转授权地址（OAuth2 / 扫码 / 统一门户重定向使用；非跳转模式如 LDAP 返回空字符串）
     */
    default String buildAuthorizeUrl(String state, String redirectUri) {
        return "";
    }

    /**
     * 校验外部凭据并解析出用户主体信息；校验失败抛出 BusinessException
     */
    ExternalAuthPrincipal authenticate(ExternalAuthRequest request);
}
