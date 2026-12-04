package com.waimai.ai.tool.config;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * AI 工具系统自动配置
 * 负责扫描和注册 AI 工具组件
 */
@Configuration
@ComponentScan("com.waimai.ai.tool")
public class AiToolAutoConfiguration {
}
