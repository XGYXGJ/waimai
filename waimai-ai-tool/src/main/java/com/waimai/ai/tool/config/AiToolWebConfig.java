package com.waimai.ai.tool.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 为 /api/ai-tools/** 注册内部密钥校验拦截器
 */
@Configuration
@RequiredArgsConstructor
public class AiToolWebConfig implements WebMvcConfigurer {

    private final InternalKeyInterceptor internalKeyInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(internalKeyInterceptor).addPathPatterns("/api/ai-tools/**");
    }
}
