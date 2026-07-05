package com.slimadmin.framework.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 安全与访问控制配置项（支持按 dev / test / prod profile 差异化收紧）
 */
@Data
@Component
@ConfigurationProperties(prefix = "slimadmin.security")
public class SecurityProperties {

    /**
     * CORS 允许的来源匹配模式（开发环境可为 *，生产环境应收紧为明确域名）
     */
    private List<String> corsAllowedOriginPatterns = new ArrayList<>(List.of("*"));

    /**
     * 是否放行 Swagger / OpenAPI 文档免登录访问（生产环境应关闭）
     */
    private boolean permitSwagger = true;

    /**
     * 是否放行全部 Actuator 端点免登录访问（默认仅放行 /actuator/health）
     */
    private boolean permitAllActuator = false;

    /**
     * 是否强制要求配置非默认高强度加密密钥 SLIMADMIN_SECRET_KEY（生产环境开启）
     */
    private boolean enforceStrongSecret = false;

    /**
     * 额外免登录放行路径
     */
    private List<String> extraPermitPaths = new ArrayList<>();
}
