package com.slimadmin.framework.log;

import java.time.LocalDateTime;

/**
 * 操作日志领域事件（解耦 framework 切面与 system 持久化）
 */
public record OperLogEvent(
        String module,
        String action,
        String method,
        String httpMethod,
        String requestUrl,
        String operUserId,
        String operIp,
        String requestParams,
        String responseSummary,
        int status,
        String errorMsg,
        long costMs,
        LocalDateTime operTime
) {}
