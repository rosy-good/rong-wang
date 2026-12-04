package com.rongwang.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rongwang.common.exception.ApiException;
import com.rongwang.config.AiProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 用 JDK 内置 HttpServer 验证 OpenAI 兼容客户端：请求构造、响应解析与错误码映射，不依赖外部网络。 */
class OpenAiCompatibleChatClientTests {

    private HttpServer server;
    private String baseUrl;
    private volatile int responseStatus = 200;
    private volatile String responseBody = """
            {"choices":[{"message":{"content":"【单选】测试题\\nA. 甲\\nB. 乙\\n答案：A"}}]}""";
    private volatile String lastPath = "";
    private volatile String lastAuth = "";
    private volatile String lastBody = "";

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            lastPath = exchange.getRequestURI().getPath();
            lastAuth = exchange.getRequestHeaders().getFirst("Authorization");
            lastBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(responseStatus, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private OpenAiCompatibleChatClient client(String apiKey) {
        return new OpenAiCompatibleChatClient(
                new AiProperties(baseUrl, "test-model", apiKey), new ObjectMapper());
    }

    @Test
    void sendsChatCompletionRequestAndReturnsContent() {
        String content = client("test-key").complete("系统提示", "用户提示");

        assertThat(content).isEqualTo("【单选】测试题\nA. 甲\nB. 乙\n答案：A");
        assertThat(lastPath).isEqualTo("/v1/chat/completions");
        assertThat(lastAuth).isEqualTo("Bearer test-key");
        assertThat(lastBody).contains("\"model\":\"test-model\"")
                .contains("\"role\":\"system\"").contains("系统提示")
                .contains("\"role\":\"user\"").contains("用户提示");
    }

    @Test
    void unauthorizedKeyMapsTo502AiKeyInvalid() {
        responseStatus = 401;
        assertThatThrownBy(() -> client("wrong-key").complete("s", "u"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.getCode()).isEqualTo("AI_KEY_INVALID");
                });
    }

    @Test
    void quotaExceededMapsTo502AiQuotaExceeded() {
        responseStatus = 429;
        assertThatThrownBy(() -> client("test-key").complete("s", "u"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.getCode()).isEqualTo("AI_QUOTA_EXCEEDED");
                });
    }

    @Test
    void serverErrorMapsTo502AiServiceError() {
        responseStatus = 500;
        assertThatThrownBy(() -> client("test-key").complete("s", "u"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.getCode()).isEqualTo("AI_SERVICE_ERROR");
                });
    }

    @Test
    void otherClientErrorMapsTo502AiServiceError() {
        responseStatus = 400;
        assertThatThrownBy(() -> client("test-key").complete("s", "u"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.getCode()).isEqualTo("AI_SERVICE_ERROR");
                });
    }

    @Test
    void emptyChoicesMapsTo502AiEmptyResponse() {
        responseStatus = 200;
        responseBody = "{\"choices\":[]}";
        assertThatThrownBy(() -> client("test-key").complete("s", "u"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.getCode()).isEqualTo("AI_EMPTY_RESPONSE");
                });
    }

    @Test
    void unparseableBodyMapsTo502AiResponseParseFailed() {
        responseStatus = 200;
        responseBody = "not-json";
        assertThatThrownBy(() -> client("test-key").complete("s", "u"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.getCode()).isEqualTo("AI_RESPONSE_PARSE_FAILED");
                });
    }
}
