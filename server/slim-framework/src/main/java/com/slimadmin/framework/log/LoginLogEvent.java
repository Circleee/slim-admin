package com.slimadmin.framework.log;

import java.time.LocalDateTime;

/**
 * 登录日志领域事件（由 AuthController 发布，system 模块异步落库）
 */
public record LoginLogEvent(
        String username,
        String realName,
        String ipAddr,
        String userAgent,
        int status,
        String message,
        LocalDateTime loginTime
) {}
