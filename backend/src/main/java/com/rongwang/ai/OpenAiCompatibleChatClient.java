package com.rongwang.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rongwang.common.exception.ApiException;
import com.rongwang.config.AiProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** OpenAI 兼容对话客户端：POST {base-url}/chat/completions，解析 choices[0].message.content。 */
@Component
public class OpenAiCompatibleChatClient implements AiChatClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(120);

    private final AiProperties properties;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public OpenAiCompatibleChatClient(AiProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    @Override
    public String complete(String systemPrompt, String userPrompt) {
        String url = properties.baseUrl() + "/chat/completions";
        String requestBody = buildRequestBody(systemPrompt, userPrompt);
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(TIMEOUT)
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + properties.apiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_BASE_URL_INVALID",
                    "AI 服务地址配置无效，请检查 RONGWANG_AI_BASE_URL");
        }

        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (java.net.http.HttpTimeoutException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_TIMEOUT",
                    "AI 服务响应超时，请稍后重试");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_INTERRUPTED",
                    "AI 请求被中断，请稍后重试");
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_UNAVAILABLE",
                    "无法连接 AI 服务，请稍后重试");
        }

        int status = response.statusCode();
        if (status == 401 || status == 403) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_KEY_INVALID",
                    "AI 密钥无效或已失效，请检查 RONGWANG_AI_API_KEY");
        }
        if (status == 402 || status == 429) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_QUOTA_EXCEEDED",
                    "AI 服务余额不足或请求过于频繁，请稍后重试");
        }
        if (status >= 500) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_SERVICE_ERROR",
                    "AI 服务暂时不可用，请稍后重试");
        }
        if (status != 200) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_SERVICE_ERROR",
                    "AI 服务返回异常（状态码 " + status + "），请稍后重试");
        }

        return extractContent(response.body());
    }

    private String buildRequestBody(String systemPrompt, String userPrompt) {
        try {
            Map<String, Object> body = Map.of(
                    "model", properties.model(),
                    "messages", List.of(
                            Map.of("role", "system", "content", systemPrompt),
                            Map.of("role", "user", "content", userPrompt)),
                    "temperature", 0.7,
                    "stream", false);
            return objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_REQUEST_BUILD_FAILED",
                    "构造 AI 请求失败，请稍后重试");
        }
    }

    private String extractContent(String responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (content.isMissingNode() || content.isNull()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_EMPTY_RESPONSE",
                        "AI 服务未返回有效内容，请稍后重试");
            }
            return content.asText();
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_RESPONSE_PARSE_FAILED",
                    "AI 返回内容无法解析，请稍后重试");
        }
    }
}
