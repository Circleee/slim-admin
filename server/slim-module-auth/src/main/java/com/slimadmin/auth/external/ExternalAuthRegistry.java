package com.slimadmin.auth.external;

import com.slimadmin.auth.external.ExternalAuthModels.ExternalProviderMeta;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 外部认证提供方注册中心：自动收集容器内全部 ExternalAuthProvider 实现
 */
@Component
public class ExternalAuthRegistry {

    private final Map<String, ExternalAuthProvider> providersByCode = new LinkedHashMap<>();

    public ExternalAuthRegistry(List<ExternalAuthProvider> providers) {
        if (providers != null) {
            for (ExternalAuthProvider provider : providers) {
                if (provider == null || provider.getProviderCode() == null || provider.getProviderCode().isBlank()) {
                    continue;
                }
                providersByCode.put(provider.getProviderCode().trim().toLowerCase(Locale.ROOT), provider);
            }
        }
    }

    public Optional<ExternalAuthProvider> find(String providerCode) {
        if (providerCode == null || providerCode.isBlank()) return Optional.empty();
        return Optional.ofNullable(providersByCode.get(providerCode.trim().toLowerCase(Locale.ROOT)));
    }

    public List<ExternalProviderMeta> listEnabledProviders() {
        return providersByCode.values().stream()
                .filter(ExternalAuthProvider::isEnabled)
                .map(p -> {
                    String authUrl = p.buildAuthorizeUrl("", "");
                    return new ExternalProviderMeta(
                            p.getProviderCode(),
                            p.getDisplayName(),
                            p.getIcon(),
                            authUrl != null && !authUrl.isBlank()
                    );
                })
                .toList();
    }
}
