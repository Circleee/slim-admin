package com.slimadmin.framework.config;

import com.slimadmin.framework.context.AppContextHolder;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 应用上下文识别拦截器：
 * 1. 优先读取请求头 X-App-Code
 * 2. 其次根据路由前缀 /app/{appCode}/** 自动识别
 * 3. 默认回落为 main（主系统）
 */
public class AppContextInterceptor implements HandlerInterceptor {

    public static final String APP_CODE_HEADER = "X-App-Code";
    private static final String APP_ROUTE_PREFIX = "/app/";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String appCode = request.getHeader(APP_CODE_HEADER);
        if (appCode == null || appCode.isBlank()) {
            appCode = resolveFromPath(request);
        }
        AppContextHolder.setAppCode(appCode);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        AppContextHolder.clear();
    }

    private String resolveFromPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        if (uri != null && uri.startsWith(APP_ROUTE_PREFIX)) {
            String rest = uri.substring(APP_ROUTE_PREFIX.length());
            int slashIdx = rest.indexOf('/');
            String segment = slashIdx >= 0 ? rest.substring(0, slashIdx) : rest;
            if (!segment.isBlank()) {
                return segment;
            }
        }
        return AppContextHolder.DEFAULT_APP_CODE;
    }
}
