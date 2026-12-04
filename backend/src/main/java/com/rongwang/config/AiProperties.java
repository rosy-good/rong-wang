package com.rongwang.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** AI 智能出题配置：OpenAI 兼容接口地址、模型与密钥（密钥仅经环境变量注入）。 */
@ConfigurationProperties(prefix = "rongwang.ai")
public record AiProperties(String baseUrl, String model, String apiKey) {
}
