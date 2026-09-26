package com.slimadmin.auth.external;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.external.ExternalAuthModels.ExternalAuthPrincipal;
import com.slimadmin.auth.external.ExternalAuthModels.ExternalAuthRequest;
import com.slimadmin.auth.external.ExternalAuthModels.ExternalProviderMeta;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.auth.service.AuthService;
import com.slimadmin.auth.service.AuthService.LoginResult;
import com.slimadmin.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 外部认证调度服务：校验提供方 → 执行外部鉴权 → 映射本地 sys_user → 统一签发 Sa-Token 会话
 */
@Service
@RequiredArgsConstructor
public class ExternalAuthService {

    private final ExternalAuthRegistry registry;
    private final SysUserMapper sysUserMapper;
    private final AuthService authService;

    public List<ExternalProviderMeta> listEnabledProviders() {
        return registry.listEnabledProviders();
    }

    public String buildAuthorizeUrl(String providerCode, String redirectUri) {
        ExternalAuthProvider provider = requireEnabledProvider(providerCode);
        String state = UUID.randomUUID().toString().replace("-", "");
        String url = provider.buildAuthorizeUrl(state, redirectUri);
        if (url == null || url.isBlank()) {
            throw new BusinessException(400, "认证渠道 [" + provider.getDisplayName() + "] 未配置跳转授权地址");
        }
        return url;
    }

    public LoginResult authenticate(String providerCode, ExternalAuthRequest request, String ip, String ua) {
        ExternalAuthProvider provider = requireEnabledProvider(providerCode);
        ExternalAuthPrincipal principal = provider.authenticate(request);
        if (principal == null) {
            throw new BusinessException(401, "外部身份认证未返回有效用户主体");
        }
        SysUserEntity user = resolveLocalUser(principal);
        if (user == null) {
            throw new BusinessException(403, "未在本系统找到匹配的账号，请联系管理员先同步用户信息");
        }
        if (Boolean.TRUE.equals(user.getDisabled())) {
            throw new BusinessException(403, "账号已被禁用，请联系管理员");
        }
        if (user.getExpireTime() != null && user.getExpireTime().isBefore(LocalDateTime.now())) {
            throw new BusinessException(403, "账号已超过有效期");
        }
        return authService.issueSessionForUser(user, ip, ua, provider.getDisplayName() + " 登录成功");
    }

    private ExternalAuthProvider requireEnabledProvider(String providerCode) {
        ExternalAuthProvider provider = registry.find(providerCode)
                .orElseThrow(() -> new BusinessException(404, "未注册的外部认证渠道：" + providerCode));
        if (!provider.isEnabled()) {
            throw new BusinessException(403, "外部认证渠道 [" + provider.getDisplayName() + "] 尚未启用");
        }
        return provider;
    }

    private SysUserEntity resolveLocalUser(ExternalAuthPrincipal p) {
        if (p.username() != null && !p.username().isBlank()) {
            SysUserEntity byUsername = sysUserMapper.selectOne(
                    new LambdaQueryWrapper<SysUserEntity>()
                            .eq(SysUserEntity::getUsername, p.username().trim())
                            .last("LIMIT 1")
            );
            if (byUsername != null) return byUsername;
        }
        if (p.employeeNo() != null && !p.employeeNo().isBlank()) {
            SysUserEntity byEmp = sysUserMapper.selectOne(
                    new LambdaQueryWrapper<SysUserEntity>()
                            .eq(SysUserEntity::getEmployeeNo, p.employeeNo().trim())
                            .last("LIMIT 1")
            );
            if (byEmp != null) return byEmp;
        }
        if (p.phone() != null && !p.phone().isBlank()) {
            return sysUserMapper.selectOne(
                    new LambdaQueryWrapper<SysUserEntity>()
                            .eq(SysUserEntity::getPhone, p.phone().trim())
                            .last("LIMIT 1")
            );
        }
        return null;
    }
}
