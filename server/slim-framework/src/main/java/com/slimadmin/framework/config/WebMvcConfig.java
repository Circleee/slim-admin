package com.slimadmin.framework.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaHttpMethod;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.ArrayList;
import java.util.List;

/**
 * Web MVC 配置：Sa-Token 登录校验拦截器 + 环境化白名单 + CORS
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final SecurityProperties securityProperties;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AppContextInterceptor())
                .addPathPatterns("/**")
                .order(0);

        String[] permitPaths = buildPermitPaths();
        registry.addInterceptor(new SaInterceptor(handle -> {
                    SaRouter.match("/**")
                            .notMatch(SaHttpMethod.OPTIONS)
                            .notMatch(permitPaths)
                            .check(r -> StpUtil.checkLogin());
                }))
                .addPathPatterns("/**")
                .order(1);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        List<String> origins = securityProperties.getCorsAllowedOriginPatterns();
        String[] patterns = (origins == null || origins.isEmpty())
                ? new String[]{"*"}
                : origins.stream().filter(s -> s != null && !s.isBlank()).map(String::trim).toArray(String[]::new);
        if (patterns.length == 0) {
            patterns = new String[]{"*"};
        }
        registry.addMapping("/**")
                .allowedOriginPatterns(patterns)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }

    private String[] buildPermitPaths() {
        List<String> paths = new ArrayList<>(List.of(
                "/user/login",
                "/user/logout",
                "/user/auth/**",
                "/sys/file/raw/**",
                "/sup/cdc/webhook/**",
                "/actuator/health",
                "/error"
        ));
        if (securityProperties.isPermitSwagger()) {
            paths.add("/swagger-ui/**");
            paths.add("/v3/api-docs/**");
        }
        if (securityProperties.isPermitAllActuator()) {
            paths.add("/actuator/**");
        }
        if (securityProperties.getExtraPermitPaths() != null) {
            for (String p : securityProperties.getExtraPermitPaths()) {
                if (p != null && !p.isBlank()) {
                    paths.add(p.trim());
                }
            }
        }
        return paths.toArray(String[]::new);
    }
}
