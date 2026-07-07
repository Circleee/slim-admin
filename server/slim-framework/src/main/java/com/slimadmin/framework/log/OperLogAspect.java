package com.slimadmin.framework.log;

import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 操作日志 AOP 切面：记录请求方法、脱敏参数、耗时、结果与异常，发布异步落库事件
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OperLogAspect {

    private static final Set<String> SENSITIVE_KEYS = Set.of("password", "oldPassword", "newPassword", "passwordHash", "token", "secretKey");

    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    @Around("@annotation(operLog)")
    public Object around(ProceedingJoinPoint pjp, OperLog operLog) throws Throwable {
        long start = System.currentTimeMillis();
        String userId = resolveUserId();
        String httpMethod = "";
        String requestUrl = "";
        String ip = "";

        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            HttpServletRequest req = attrs.getRequest();
            httpMethod = req.getMethod();
            requestUrl = req.getRequestURI();
            ip = extractClientIp(req);
        }

        String methodSig = pjp.getSignature().getDeclaringType().getSimpleName() + "." + pjp.getSignature().getName();
        String paramsJson = safeSerializeArgs(pjp.getArgs());
        int status = 1;
        String errorMsg = "";
        String respSummary = "";

        try {
            Object result = pjp.proceed();
            respSummary = truncate(safeSerialize(result), 800);
            return result;
        } catch (Throwable ex) {
            status = 0;
            errorMsg = truncate(ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName(), 1000);
            throw ex;
        } finally {
            long cost = System.currentTimeMillis() - start;
            try {
                eventPublisher.publishEvent(new OperLogEvent(
                        operLog.module(),
                        operLog.action(),
                        methodSig,
                        httpMethod,
                        requestUrl,
                        userId,
                        ip,
                        truncate(paramsJson, 2000),
                        respSummary,
                        status,
                        errorMsg,
                        cost,
                        LocalDateTime.now()
                ));
            } catch (Exception e) {
                log.warn("Failed to publish oper log event: {}", e.getMessage());
            }
        }
    }

    private String resolveUserId() {
        try {
            return StpUtil.isLogin() ? StpUtil.getLoginIdAsString() : "";
        } catch (Exception e) {
            return "";
        }
    }

    private String safeSerializeArgs(Object[] args) {
        if (args == null || args.length == 0) return "";
        List<Object> filtered = new ArrayList<>();
        for (Object arg : args) {
            if (arg == null || arg instanceof HttpServletRequest || arg instanceof HttpServletResponse) {
                continue;
            }
            if (arg instanceof MultipartFile mf) {
                filtered.add(Map.of("file", mf.getOriginalFilename() == null ? "upload" : mf.getOriginalFilename(), "size", mf.getSize()));
                continue;
            }
            filtered.add(maskSensitive(arg));
        }
        return safeSerialize(filtered);
    }

    @SuppressWarnings("unchecked")
    private Object maskSensitive(Object obj) {
        try {
            String raw = objectMapper.writeValueAsString(obj);
            Object parsed = objectMapper.readValue(raw, Object.class);
            if (parsed instanceof Map<?, ?> map) {
                Map<String, Object> copy = new LinkedHashMap<>();
                for (Map.Entry<?, ?> e : map.entrySet()) {
                    String k = String.valueOf(e.getKey());
                    copy.put(k, SENSITIVE_KEYS.contains(k) ? "******" : e.getValue());
                }
                return copy;
            }
            return parsed;
        } catch (Exception e) {
            return String.valueOf(obj);
        }
    }

    private String safeSerialize(Object obj) {
        if (obj == null) return "";
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return String.valueOf(obj);
        }
    }

    public static String extractClientIp(HttpServletRequest req) {
        if (req == null) return "";
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        String realIp = req.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return req.getRemoteAddr() == null ? "" : req.getRemoteAddr();
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
