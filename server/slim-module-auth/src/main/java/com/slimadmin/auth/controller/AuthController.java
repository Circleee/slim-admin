package com.slimadmin.auth.controller;

import com.slimadmin.auth.service.AuthService;
import com.slimadmin.auth.service.AuthService.ChangePasswordRequest;
import com.slimadmin.auth.service.AuthService.LoginRequest;
import com.slimadmin.auth.service.AuthService.LoginResponse;
import com.slimadmin.auth.service.AuthService.LoginResult;
import com.slimadmin.auth.service.AuthService.ProfileUpdateRequest;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.log.OperLogAspect;
import com.slimadmin.framework.web.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 统一认证控制器（普通账号 + BCrypt 密码校验 + Sa-Token 会话签发 + 登录日志事件）
 */
@Tag(name = "统一认证中心")
@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "账号密码登录")
    @PostMapping("/login")
    public R<LoginResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpReq) {
        LoginResult res = authService.login(
                request,
                OperLogAspect.extractClientIp(httpReq),
                httpReq.getHeader("User-Agent")
        );
        return R.ok(res.message(), res.response());
    }

    @Operation(summary = "获取当前已登录用户信息")
    @GetMapping("/info")
    public R<Map<String, Object>> userInfo() {
        return R.ok(authService.getCurrentUserInfo());
    }

    @Operation(summary = "更新当前登录用户个人资料")
    @OperLog(module = "个人中心", action = "更新个人资料")
    @PutMapping("/profile")
    public R<Void> updateProfile(@Valid @RequestBody ProfileUpdateRequest req) {
        authService.updateProfile(req);
        return R.ok("个人资料已保存", null);
    }

    @Operation(summary = "修改当前登录用户密码")
    @OperLog(module = "个人中心", action = "修改密码")
    @PutMapping("/password")
    public R<Void> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        authService.changePassword(req);
        return R.ok("密码修改成功，请重新登录", null);
    }

    @Operation(summary = "退出登录并销毁会话")
    @PostMapping("/logout")
    public R<Void> logout(HttpServletRequest httpReq) {
        String okMsg = authService.logout(
                OperLogAspect.extractClientIp(httpReq),
                httpReq.getHeader("User-Agent")
        );
        return R.ok(okMsg, null);
    }
}
