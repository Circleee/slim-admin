package com.slimadmin.system.service;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 在线用户会话监控与强制下线服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysOnlineUserService {

    private final SysUserMapper userMapper;

    public record OnlineUserRecord(
            String sessionId,
            String maskedToken,
            String userId,
            String username,
            String realName,
            String orgName,
            String ipAddr,
            String browser,
            String os,
            String loginTime,
            long remainSeconds,
            boolean current
    ) {}

    public PageResult<OnlineUserRecord> page(String username, String realName, String ipAddr, long pageNum, long pageSize) {
        String currentToken = StpUtil.getTokenValue();
        List<String> tokenKeys = StpUtil.searchTokenValue("", 0, -1, true);
        if (tokenKeys == null || tokenKeys.isEmpty()) {
            return PageResult.of(0, pageNum, pageSize, List.of());
        }

        record RawSession(String tokenValue, String userId, long timeout) {}
        List<RawSession> activeSessions = new ArrayList<>();
        Set<String> userIds = new HashSet<>();

        for (String key : tokenKeys) {
            String token = extractToken(key);
            if (token.isBlank()) continue;
            Object loginIdObj = StpUtil.getLoginIdByToken(token);
            if (loginIdObj == null) continue;
            long timeout = StpUtil.getTokenTimeout(token);
            if (timeout == -2L) continue;
            long activeTimeout = StpUtil.stpLogic.getTokenActiveTimeoutByToken(token);
            if (activeTimeout == -2L) continue;
            long remainSeconds = resolveRemainSeconds(timeout, activeTimeout);
            String uid = String.valueOf(loginIdObj);
            activeSessions.add(new RawSession(token, uid, remainSeconds));
            userIds.add(uid);
        }

        if (activeSessions.isEmpty()) {
            return PageResult.of(0, pageNum, pageSize, List.of());
        }

        Map<String, SysUserEntity> userMap = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUserEntity::getId, u -> u, (a, b) -> a));

        String kwUser = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        String kwReal = realName == null ? "" : realName.trim().toLowerCase(Locale.ROOT);
        String kwIp = ipAddr == null ? "" : ipAddr.trim().toLowerCase(Locale.ROOT);

        List<OnlineUserRecord> all = new ArrayList<>();
        for (RawSession rs : activeSessions) {
            SysUserEntity user = userMap.get(rs.userId());
            String uname = user != null ? safeStr(user.getUsername()) : rs.userId();
            String rname = user != null ? safeStr(user.getRealName()) : "-";
            String oname = user != null ? safeStr(user.getOrgName()) : "-";

            String ip = "-";
            String browser = "-";
            String os = "-";
            String loginTime = "";
            try {
                SaSession tokenSession = StpUtil.stpLogic.getTokenSessionByToken(rs.tokenValue(), false);
                if (tokenSession != null) {
                    ip = strAttr(tokenSession, "loginIp", "-");
                    browser = strAttr(tokenSession, "browser", "-");
                    os = strAttr(tokenSession, "os", "-");
                    loginTime = strAttr(tokenSession, "loginTime", "");
                }
            } catch (Exception e) {
                log.debug("读取在线会话扩展属性失败：userId={}, err={}", rs.userId(), e.getMessage());
            }

            if (!kwUser.isEmpty() && !uname.toLowerCase(Locale.ROOT).contains(kwUser)) continue;
            if (!kwReal.isEmpty() && !rname.toLowerCase(Locale.ROOT).contains(kwReal)) continue;
            if (!kwIp.isEmpty() && !ip.toLowerCase(Locale.ROOT).contains(kwIp)) continue;

            all.add(new OnlineUserRecord(
                    hashSessionId(rs.tokenValue()),
                    maskToken(rs.tokenValue()),
                    rs.userId(),
                    uname,
                    rname,
                    oname,
                    ip,
                    browser,
                    os,
                    loginTime,
                    rs.timeout(),
                    rs.tokenValue().equals(currentToken)
            ));
        }

        all.sort(Comparator.comparing(OnlineUserRecord::loginTime, Comparator.nullsLast(Comparator.reverseOrder())));

        long total = all.size();
        long pNum = Math.max(1L, pageNum);
        long pSize = Math.min(200L, Math.max(1L, pageSize));
        int fromIdx = (int) Math.min(total, (pNum - 1L) * pSize);
        int toIdx = (int) Math.min(total, fromIdx + pSize);
        return PageResult.of(total, pNum, pSize, all.subList(fromIdx, toIdx));
    }

    public void forceLogout(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new BusinessException(400, "会话编号不能为空");
        }
        String targetSid = sessionId.trim();
        String currentToken = StpUtil.getTokenValue();
        List<String> tokenKeys = StpUtil.searchTokenValue("", 0, -1, true);
        if (tokenKeys != null) {
            for (String key : tokenKeys) {
                String token = extractToken(key);
                if (token.isBlank()) continue;
                if (targetSid.equals(hashSessionId(token))) {
                    if (token.equals(currentToken)) {
                        throw new BusinessException(400, "不可强制下线当前正在使用的会话");
                    }
                    StpUtil.logoutByTokenValue(token);
                    return;
                }
            }
        }
        throw new BusinessException(404, "该会话已过期或已下线");
    }

    public void kickUser(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new BusinessException(400, "用户 ID 不能为空");
        }
        if (StpUtil.getLoginIdAsString().equals(userId.trim())) {
            throw new BusinessException(400, "不可踢出当前登录账号");
        }
        StpUtil.kickout(userId.trim());
    }

    private String extractToken(String key) {
        if (key == null || key.isBlank()) return "";
        int idx = key.lastIndexOf(':');
        return idx >= 0 ? key.substring(idx + 1) : key;
    }

    private String hashSessionId(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 12; i++) {
                sb.append(String.format("%02x", digest[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(token.hashCode());
        }
    }

    private String maskToken(String token) {
        if (token == null || token.length() <= 10) return "******";
        return token.substring(0, 6) + "****" + token.substring(token.length() - 4);
    }

    private String strAttr(SaSession session, String key, String fallback) {
        Object v = session.get(key);
        return (v == null || String.valueOf(v).isBlank()) ? fallback : String.valueOf(v);
    }

    private long resolveRemainSeconds(long timeout, long activeTimeout) {
        if (timeout < 0) {
            return activeTimeout;
        }
        if (activeTimeout < 0) {
            return timeout;
        }
        return Math.min(timeout, activeTimeout);
    }

    private String safeStr(String s) {
        return s == null ? "" : s;
    }
}
