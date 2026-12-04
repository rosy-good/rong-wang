package com.rongwang.question.web;

import com.rongwang.ai.AiChatClient;
import com.rongwang.auth.model.UserRole;
import com.rongwang.auth.session.LoginUser;
import com.rongwang.auth.session.SessionAuthInterceptor;
import com.rongwang.common.exception.ApiException;
import com.rongwang.common.exception.GlobalExceptionHandler;
import com.rongwang.config.AiProperties;
import com.rongwang.config.WebMvcConfig;
import com.rongwang.question.dto.ImportDtos.ImportPreview;
import com.rongwang.question.dto.ImportDtos.PreviewItem;
import com.rongwang.question.dto.ImportDtos.PreviewQuestion;
import com.rongwang.question.dto.ImportDtos.PreviewRequest;
import com.rongwang.question.dto.QuestionDtos.Option;
import com.rongwang.question.service.AiQuestionService;
import com.rongwang.question.service.QuestionService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** AI 智能出题接口：鉴权、CSRF、参数校验、密钥门禁、正常生成与 AI 失败映射。 */
@WebMvcTest(QuestionController.class)
@Import({
        GlobalExceptionHandler.class,
        SessionAuthInterceptor.class,
        WebMvcConfig.class,
        AiQuestionService.class
})
class AiQuestionWebTests {

    private static final String CSRF = "token-abc";
    private static final String VALID_BODY = """
            {"topic":"Java 基础","type":"SINGLE","count":5}""";
    private static final String AI_TEXT = """
            【单选】测试题干
            A. 甲
            B. 乙
            答案：A""";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AiChatClient chatClient;

    @MockitoBean
    private QuestionService questionService;

    @MockitoBean
    private AiProperties aiProperties;

    private MockHttpSession teacherSession() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("LOGIN_USER", new LoginUser(1L, "teacher001", "王老师", UserRole.TEACHER));
        session.setAttribute("RW_CSRF_TOKEN", CSRF);
        return session;
    }

    private ResultActions postAi(MockHttpSession session, String csrfHeader, String body) throws Exception {
        var builder = post("/v1/teacher/courses/7/questions/ai-generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (session != null) builder.session(session);
        if (csrfHeader != null) builder.header("X-CSRF-Token", csrfHeader);
        return mockMvc.perform(builder);
    }

    @Test
    void unauthenticatedRequestIsRejected() throws Exception {
        postAi(null, null, VALID_BODY)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("请先登录"));
    }

    @Test
    void missingCsrfTokenIsRejected() throws Exception {
        postAi(teacherSession(), null, VALID_BODY)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    @Test
    void wrongCsrfTokenIsRejected() throws Exception {
        postAi(teacherSession(), "wrong-token", VALID_BODY)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    @Test
    void blankTopicIsRejected() throws Exception {
        postAi(teacherSession(), CSRF, """
                {"topic":"","type":"SINGLE","count":5}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("请填写出题主题"));
    }

    @Test
    void invalidTypeIsRejected() throws Exception {
        postAi(teacherSession(), CSRF, """
                {"topic":"Java 基础","type":"ESSAY","count":5}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("题型仅支持 SINGLE、MULTIPLE 或 JUDGMENT"));
    }

    @Test
    void zeroCountIsRejected() throws Exception {
        postAi(teacherSession(), CSRF, """
                {"topic":"Java 基础","type":"SINGLE","count":0}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("题目数量至少 1 道"));
    }

    @Test
    void excessiveCountIsRejected() throws Exception {
        postAi(teacherSession(), CSRF, """
                {"topic":"Java 基础","type":"SINGLE","count":21}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("一次最多生成 20 道题"));
    }

    @Test
    void invalidDifficultyIsRejected() throws Exception {
        postAi(teacherSession(), CSRF, """
                {"topic":"Java 基础","type":"SINGLE","count":5,"difficulty":"HARDER"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("难度仅支持 EASY、MEDIUM 或 HARD"));
    }

    @Test
    void scoreWithTooManyDecimalsIsRejected() throws Exception {
        postAi(teacherSession(), CSRF, """
                {"topic":"Java 基础","type":"SINGLE","count":5,"score":2.555}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("分值最多两位小数"));
    }

    @Test
    void unconfiguredApiKeyReturns503() throws Exception {
        when(aiProperties.apiKey()).thenReturn("");

        postAi(teacherSession(), CSRF, VALID_BODY)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AI_NOT_CONFIGURED"))
                .andExpect(jsonPath("$.message").value("未配置 AI 密钥（RONGWANG_AI_API_KEY），请先配置后再使用 AI 出题"));

        verifyNoInteractions(chatClient);
    }

    @Test
    void successfulGenerationReturnsParsedPreview() throws Exception {
        when(aiProperties.apiKey()).thenReturn("test-key");
        when(chatClient.complete(anyString(), anyString())).thenReturn(AI_TEXT);
        when(questionService.preview(any(), eq(7L), any()))
                .thenReturn(new ImportPreview(List.of(new PreviewItem(1,
                        new PreviewQuestion("SINGLE", "测试题干",
                                List.of(new Option("A", "甲"), new Option("B", "乙")),
                                List.of("A"), "2.00", "解析"),
                        List.of())), List.of()));

        postAi(teacherSession(), CSRF, VALID_BODY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.items[0].index").value(1))
                .andExpect(jsonPath("$.data.items[0].question.type").value("SINGLE"))
                .andExpect(jsonPath("$.data.items[0].question.correctAnswer[0]").value("A"))
                .andExpect(jsonPath("$.data.items[0].errors").isEmpty())
                .andExpect(jsonPath("$.data.warnings").isEmpty());

        ArgumentCaptor<PreviewRequest> captor = ArgumentCaptor.forClass(PreviewRequest.class);
        verify(questionService).preview(any(LoginUser.class), eq(7L), captor.capture());
        assertThat(captor.getValue().text()).isEqualTo(AI_TEXT);
    }

    @Test
    void aiFailureMapsTo502() throws Exception {
        when(aiProperties.apiKey()).thenReturn("test-key");
        when(chatClient.complete(anyString(), anyString()))
                .thenThrow(new ApiException(HttpStatus.BAD_GATEWAY, "AI_SERVICE_ERROR",
                        "AI 服务暂时不可用，请稍后重试"));

        postAi(teacherSession(), CSRF, VALID_BODY)
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("AI_SERVICE_ERROR"))
                .andExpect(jsonPath("$.message").value("AI 服务暂时不可用，请稍后重试"));
    }
}
