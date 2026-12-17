package com.slimadmin.auth.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.crypto.PasswordUtil;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.i18n.I18nConfig.I18nHelper;
import com.slimadmin.framework.log.LoginLogEvent;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 统一认证核心业务服务（账号密码校验、Sa-Token 会话签发、个人资料与密码维护）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SysUserMapper sysUserMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final I18nHelper i18n;

    public record LoginRequest(
            @NotBlank(message = "用户名不能为空") String username,
            @NotBlank(message = "密码不能为空") String password
    ) {}

    public record ProfileUpdateRequest(
            @NotBlank(message = "姓名不能为空") String realName,
            String phone,
            String email,
            String gender,
            String remark
    ) {}

    public record ChangePasswordRequest(
            @NotBlank(message = "原密码不能为空") String oldPassword,
            @NotBlank(message = "新密码不能为空") String newPassword
    ) {}

    public record LoginResponse(
            String token,
            String tokenName,
            String userId,
            String username,
            String realName,
            String employeeNo,
            String avatar,
            String orgCode,
            String orgName
    ) {}

    public record LoginResult(String message, LoginResponse response) {}

    public LoginResult login(LoginRequest request, String ip, String ua) {
        String username = request.username().trim();
        SysUserEntity user = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUserEntity>()
                        .eq(SysUserEntity::getUsername, username)
                        .last("LIMIT 1")
        );
        if (user == null) {
            String msg = i18n.msg("auth.bad.credentials", "用户名或密码错误");
            publishLoginLog(username, "", ip, ua, 0, msg);
            throw new BusinessException(400, msg);
        }
        if (Boolean.TRUE.equals(user.getDisabled())) {
            String msg = i18n.msg("auth.user.disabled", "账号已被禁用，请联系管理员");
            publishLoginLog(username, user.getRealName(), ip, ua, 0, msg);
            throw new BusinessException(403, msg);
        }
        if (user.getExpireTime() != null && user.getExpireTime().isBefore(LocalDateTime.now())) {
            String msg = i18n.msg("auth.user.expired", "账号已超过有效期");
            publishLoginLog(username, user.getRealName(), ip, ua, 0, msg);
            throw new BusinessException(403, msg);
        }
        if (!PasswordUtil.matches(request.password(), user.getPasswordHash())) {
            String msg = i18n.msg("auth.bad.credentials", "用户名或密码错误");
            publishLoginLog(username, user.getRealName(), ip, ua, 0, msg);
            throw new BusinessException(400, msg);
        }

        String okMsg = i18n.msg("auth.login.success", "登录成功");
        return issueSessionForUser(user, ip, ua, okMsg);
    }

    /**
     * 为已通过身份校验的本地用户统一签发 Sa-Token 会话并写入登录日志（供账号密码与外部 SSO/OAuth2 共用）
     */
    public LoginResult issueSessionForUser(SysUserEntity user, String ip, String ua, String okMsg) {
        StpUtil.login(user.getId());
        try {
            var tokenSession = StpUtil.getTokenSession();
            tokenSession.set("loginIp", ip == null ? "" : ip);
            tokenSession.set("browser", parseBrowser(ua));
            tokenSession.set("os", parseOs(ua));
            tokenSession.set("loginTime", LocalDateTime.now().format(DT_FMT));
        } catch (Exception e) {
            log.warn("写入会话终端属性失败：userId={}, err={}", user.getId(), e.getMessage());
        }
        String finalMsg = (okMsg == null || okMsg.isBlank()) ? i18n.msg("auth.login.success", "登录成功") : okMsg;
        publishLoginLog(user.getUsername(), user.getRealName(), ip, ua, 1, finalMsg);

        LoginResponse resp = new LoginResponse(
                StpUtil.getTokenValue(),
                StpUtil.getTokenName(),
                user.getId(),
                user.getUsername(),
                user.getRealName(),
                user.getEmployeeNo(),
                user.getAvatar() == null ? "" : user.getAvatar(),
                user.getOrgCode(),
                user.getOrgName()
        );
        return new LoginResult(finalMsg, resp);
    }

    public Map<String, Object> getCurrentUserInfo() {
        String userId = StpUtil.getLoginIdAsString();
        SysUserEntity user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(401, "用户不存在或会话失效");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("realName", user.getRealName());
        data.put("employeeNo", user.getEmployeeNo());
        data.put("avatar", user.getAvatar() == null ? "" : user.getAvatar());
        data.put("phone", user.getPhone());
        data.put("email", user.getEmail());
        data.put("gender", user.getGender());
        data.put("remark", user.getRemark());
        data.put("orgId", user.getOrgId());
        data.put("orgCode", user.getOrgCode());
        data.put("orgName", user.getOrgName());
        data.put("roles", StpUtil.getRoleList());
        data.put("permissions", StpUtil.getPermissionList());
        return data;
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateProfile(ProfileUpdateRequest req) {
        String userId = StpUtil.getLoginIdAsString();
        SysUserEntity user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(401, "用户不存在或会话失效");
        }
        user.setRealName(req.realName().trim());
        if (req.phone() != null) user.setPhone(req.phone().trim());
        if (req.email() != null) user.setEmail(req.email().trim());
        if (req.gender() != null) user.setGender(req.gender().trim());
        if (req.remark() != null) user.setRemark(req.remark().trim());
        sysUserMapper.updateById(user);
    }

    @Transactional(rollbackFor = Exception.class)
    public void changePassword(ChangePasswordRequest req) {
        String userId = StpUtil.getLoginIdAsString();
        SysUserEntity user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(401, "用户不存在或会话失效");
        }
        if (!PasswordUtil.matches(req.oldPassword(), user.getPasswordHash())) {
            throw new BusinessException(400, "原密码不正确");
        }
        if (req.oldPassword().equals(req.newPassword())) {
            throw new BusinessException(400, "新密码不能与原密码相同");
        }
        user.setPasswordHash(PasswordUtil.encode(req.newPassword()));
        sysUserMapper.updateById(user);
        StpUtil.logout();
    }

    public String logout(String ip, String ua) {
        String okMsg = i18n.msg("auth.logout.success", "已安全退出系统");
        if (StpUtil.isLogin()) {
            String userId = StpUtil.getLoginIdAsString();
            SysUserEntity user = sysUserMapper.selectById(userId);
            if (user != null) {
                publishLoginLog(user.getUsername(), user.getRealName(), ip, ua, 1, okMsg);
            }
            StpUtil.logout();
        }
        return okMsg;
    }

    private void publishLoginLog(String username, String realName, String ip, String ua, int status, String msg) {
        try {
            eventPublisher.publishEvent(new LoginLogEvent(username, realName, ip, ua == null ? "" : ua, status, msg, LocalDateTime.now()));
        } catch (Exception e) {
            log.warn("发布登录日志事件失败：username={}, err={}", username, e.getMessage());
        }
    }

    private String parseBrowser(String ua) {
        if (ua == null || ua.isBlank()) return "未知";
        String u = ua.toLowerCase(Locale.ROOT);
        if (u.contains("edg/")) return "Edge";
        if (u.contains("chrome/")) return "Chrome";
        if (u.contains("firefox/")) return "Firefox";
        if (u.contains("safari/")) return "Safari";
        return "其他";
    }

    private String parseOs(String ua) {
        if (ua == null || ua.isBlank()) return "未知";
        String u = ua.toLowerCase(Locale.ROOT);
        if (u.contains("windows")) return "Windows";
        if (u.contains("mac os")) return "macOS";
        if (u.contains("android")) return "Android";
        if (u.contains("iphone") || u.contains("ipad")) return "iOS";
        if (u.contains("linux")) return "Linux";
        return "其他";
    }
}
