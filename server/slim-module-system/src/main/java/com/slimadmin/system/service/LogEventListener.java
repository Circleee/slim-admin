package com.slimadmin.system.service;

import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.log.LoginLogEvent;
import com.slimadmin.framework.log.OperLogEvent;
import com.slimadmin.system.domain.SysLoginLogEntity;
import com.slimadmin.system.domain.SysOperLogEntity;
import com.slimadmin.system.mapper.SysLoginLogMapper;
import com.slimadmin.system.mapper.SysOperLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 审计日志异步事件监听器（将操作日志与登录日志写入 PostgreSQL）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LogEventListener {

    private final SysOperLogMapper operLogMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final SysUserMapper userMapper;

    @Async
    @EventListener
    public void onOperLog(OperLogEvent event) {
        try {
            SysOperLogEntity entity = new SysOperLogEntity();
            entity.setModule(event.module());
            entity.setAction(event.action());
            entity.setMethod(event.method());
            entity.setHttpMethod(event.httpMethod());
            entity.setRequestUrl(event.requestUrl());
            entity.setOperUserId(event.operUserId());
            if (event.operUserId() != null && !event.operUserId().isBlank()) {
                SysUserEntity u = userMapper.selectById(event.operUserId());
                if (u != null) {
                    entity.setOperUsername(u.getUsername());
                    entity.setOperRealName(u.getRealName());
                    entity.setOperOrgName(u.getOrgName());
                }
            }
            entity.setOperIp(event.operIp());
            entity.setRequestParams(event.requestParams());
            entity.setResponseSummary(event.responseSummary());
            entity.setStatus(event.status());
            entity.setErrorMsg(event.errorMsg());
            entity.setCostMs(event.costMs());
            entity.setOperTime(event.operTime());
            operLogMapper.insert(entity);
        } catch (Exception e) {
            log.warn("Persist oper log failed: {}", e.getMessage());
        }
    }

    @Async
    @EventListener
    public void onLoginLog(LoginLogEvent event) {
        try {
            SysLoginLogEntity entity = new SysLoginLogEntity();
            entity.setUsername(event.username());
            entity.setRealName(event.realName());
            entity.setIpAddr(event.ipAddr());
            entity.setUserAgent(event.userAgent());
            entity.setBrowser(parseBrowser(event.userAgent()));
            entity.setOs(parseOs(event.userAgent()));
            entity.setStatus(event.status());
            entity.setMessage(event.message());
            entity.setLoginTime(event.loginTime());
            loginLogMapper.insert(entity);
        } catch (Exception e) {
            log.warn("Persist login log failed: {}", e.getMessage());
        }
    }

    private String parseBrowser(String ua) {
        if (ua == null || ua.isBlank()) return "Unknown";
        String u = ua.toLowerCase();
        if (u.contains("edg/")) return "Edge";
        if (u.contains("chrome/")) return "Chrome";
        if (u.contains("firefox/")) return "Firefox";
        if (u.contains("safari/") && !u.contains("chrome")) return "Safari";
        if (u.contains("curl")) return "curl";
        return "Other";
    }

    private String parseOs(String ua) {
        if (ua == null || ua.isBlank()) return "Unknown";
        String u = ua.toLowerCase();
        if (u.contains("windows")) return "Windows";
        if (u.contains("mac os") || u.contains("macintosh")) return "macOS";
        if (u.contains("android")) return "Android";
        if (u.contains("iphone") || u.contains("ipad")) return "iOS";
        if (u.contains("linux")) return "Linux";
        return "Other";
    }
}
