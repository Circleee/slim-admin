package com.slimadmin.framework.config;

import com.slimadmin.framework.crypto.SecretCryptoUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * 启动期安全护栏：生产环境下若未配置高强度对称加密密钥或仍使用默认开发密钥，直接阻断启动
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SecurityStartupGuard implements ApplicationRunner {

    private final SecurityProperties securityProperties;
    private final Environment environment;

    @Override
    public void run(ApplicationArguments args) {
        boolean prodActive = Arrays.stream(environment.getActiveProfiles())
                .anyMatch(p -> "prod".equalsIgnoreCase(p) || "production".equalsIgnoreCase(p));
        boolean enforce = securityProperties.isEnforceStrongSecret() || prodActive;
        verifySecret(enforce, SecretCryptoUtil.resolveRawSecret());
    }

    public static void verifySecret(boolean enforce, String rawSecret) {
        if (!SecretCryptoUtil.isWeakOrDefaultSecret(rawSecret)) {
            return;
        }
        if (enforce) {
            throw new IllegalStateException(
                    "安全校验失败：生产环境必须通过环境变量 SLIMADMIN_SECRET_KEY（或 JVM 参数 slimadmin.secret.key）配置至少 16 位且非默认的加密密钥"
            );
        }
        log.warn("当前正在使用默认开发对称加密密钥（SLIMADMIN_SECRET_KEY 未配置），切勿直接用于生产环境");
    }
}
