package com.slimadmin.framework.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI slimAdminOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("SlimAdmin 通用管理平台 API")
                        .version("1.0.0")
                        .description("模块化单体多应用后端：主系统底座（/user、/sys）与按模块装配的业务应用（/app/{appCode}）"));
    }

    @Bean
    public GroupedOpenApi platformCoreApi() {
        return GroupedOpenApi.builder()
                .group("01-主系统底座")
                .pathsToMatch("/user/**", "/sys/**")
                .build();
    }

    @Bean
    public GroupedOpenApi modularAppsApi() {
        return GroupedOpenApi.builder()
                .group("02-业务应用模块")
                .pathsToMatch("/app/**")
                .build();
    }
}
