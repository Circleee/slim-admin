package com.slimadmin.framework.i18n;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * 后端国际化配置与消息解析助手（优先解析请求头 Accept-Language，默认简体中文）
 */
@Configuration
public class I18nConfig {

    @Bean
    public MessageSource messageSource() {
        ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
        source.setBasename("classpath:i18n/messages");
        source.setDefaultEncoding(StandardCharsets.UTF_8.name());
        source.setFallbackToSystemLocale(false);
        return source;
    }

    @Bean
    public LocaleResolver localeResolver() {
        AcceptHeaderLocaleResolver resolver = new AcceptHeaderLocaleResolver();
        resolver.setDefaultLocale(Locale.SIMPLIFIED_CHINESE);
        resolver.setSupportedLocales(List.of(Locale.SIMPLIFIED_CHINESE, Locale.CHINA, Locale.US, Locale.ENGLISH));
        return resolver;
    }

    @Component
    public static class I18nHelper {
        private final MessageSource messageSource;

        public I18nHelper(MessageSource messageSource) {
            this.messageSource = messageSource;
        }

        public String msg(String code, String defaultMsg, Object... args) {
            Locale locale = resolveRequestLocale();
            return messageSource.getMessage(code, args, defaultMsg, locale);
        }

        private Locale resolveRequestLocale() {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                HttpServletRequest req = attrs.getRequest();
                String header = req.getHeader("Accept-Language");
                if (header != null && !header.isBlank()) {
                    String primary = header.split(",")[0].split(";")[0].trim();
                    if (!primary.isBlank()) {
                        return Locale.forLanguageTag(primary);
                    }
                }
            }
            Locale ctxLocale = LocaleContextHolder.getLocale();
            return ctxLocale == null ? Locale.SIMPLIFIED_CHINESE : ctxLocale;
        }
    }
}
