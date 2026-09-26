package com.slimadmin.auth.external;

import com.slimadmin.auth.external.ExternalAuthModels.ExternalAuthRequest;
import com.slimadmin.auth.external.ExternalAuthModels.ExternalProviderMeta;
import com.slimadmin.auth.service.AuthService.LoginResponse;
import com.slimadmin.auth.service.AuthService.LoginResult;
import com.slimadmin.framework.log.OperLogAspect;
import com.slimadmin.framework.web.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 外部统一认证扩展入口（SSO / OAuth2 / 企微 / 钉钉 / LDAP）
 */
@Tag(name = "外部认证扩展中心")
@RestController
@RequestMapping("/user/auth")
@RequiredArgsConstructor
public class ExternalAuthController {

    private final ExternalAuthService externalAuthService;

    @Operation(summary = "查询当前已启用的外部认证渠道列表")
    @GetMapping("/providers")
    public R<List<ExternalProviderMeta>> listProviders() {
        return R.ok(externalAuthService.listEnabledProviders());
    }

    @Operation(summary = "获取外部认证渠道的跳转授权链接")
    @GetMapping("/authorize/{provider}")
    public R<Map<String, String>> authorizeUrl(
            @PathVariable String provider,
            @RequestParam(required = false, defaultValue = "") String redirectUri
    ) {
        String url = externalAuthService.buildAuthorizeUrl(provider, redirectUri);
        return R.ok(Map.of("authorizeUrl", url));
    }

    @Operation(summary = "使用外部认证渠道凭据完成统一登录")
    @PostMapping("/external/{provider}")
    public R<LoginResponse> externalLogin(
            @PathVariable String provider,
            @RequestBody(required = false) ExternalAuthRequest request,
            HttpServletRequest httpReq
    ) {
        LoginResult res = externalAuthService.authenticate(
                provider,
                request,
                OperLogAspect.extractClientIp(httpReq),
                httpReq.getHeader("User-Agent")
        );
        return R.ok(res.message(), res.response());
    }
}
