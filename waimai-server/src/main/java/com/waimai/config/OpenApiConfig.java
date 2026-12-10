package com.waimai.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Springdoc / OpenAPI 3 在线接口文档配置。
 * 访问地址：/swagger-ui.html 或 /swagger-ui/index.html
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "BearerAuth";

    @Bean
    public OpenAPI waimaiOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("小饿外卖 · 全栈四端平台 API 文档")
                        .version("v1.0.0")
                        .description("覆盖用户端 H5、骑手端 H5、商户端 Web、管理端 Web 以及 AI 工具系统的全部 REST 接口。点击右上角 Authorize 填入登录获得的 accessToken 即可在线调试。")
                        .contact(new Contact().name("XiaoE Delivery")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                                .name("Authorization")
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("填入登录接口返回的 accessToken（无需手动加 Bearer 前缀）")));
    }
}
