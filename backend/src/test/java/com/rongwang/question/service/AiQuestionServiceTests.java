package com.rongwang.question.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rongwang.ai.AiChatClient;
import com.rongwang.auth.model.UserRole;
import com.rongwang.auth.session.LoginUser;
import com.rongwang.common.exception.ApiException;
import com.rongwang.config.AiProperties;
import com.rongwang.course.service.CourseService;
import com.rongwang.question.dto.AiGenerateRequest;
import com.rongwang.question.dto.ImportDtos.ImportPreview;
import com.rongwang.question.mapper.QuestionMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** AI 出题服务：提示词构造、密钥门禁，以及 AI 输出复用批量导入解析/校验链（真实 QuestionService + 模拟依赖）。 */
class AiQuestionServiceTests {

    private static final LoginUser TEACHER =
            new LoginUser(1L, "teacher001", "王老师", UserRole.TEACHER);

    private static final String SAMPLE_TEXT = """
            【单选】Java 中 int 类型的默认值是什么？
            A. 0
            B. null
            C. 空字符串
            D. 未定义
            答案：A
            解析：整型默认值为 0。
            分值：2.50

            【多选】以下哪些属于 Java 基本数据类型？
            A. int
            B. String
            C. boolean
            D. char
            答案：A、C、D
            解析：String 是引用类型。

            【判断】Java 语言是面向对象的编程语言。
            答案：正确
            解析：Java 是面向对象语言。""";

    private final AiChatClient chatClient = mock(AiChatClient.class);
    private final CourseService courses = mock(CourseService.class);
    private final QuestionService questions =
            new QuestionService(mock(QuestionMapper.class), courses, new ObjectMapper());

    private AiQuestionService service(String apiKey) {
        return new AiQuestionService(chatClient, new AiProperties(
                "https://api.siliconflow.cn/v1", "test-model", apiKey), questions);
    }

    private AiGenerateRequest request(String type, Integer count, String difficulty, BigDecimal score) {
        return new AiGenerateRequest("Java 基础", type, count, difficulty, score);
    }

    @Test
    void unconfiguredApiKeyReturns503BeforeCallingAi() {
        assertThatThrownBy(() -> service("").generate(TEACHER, 7L, request("SINGLE", 5, null, null)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(e.getCode()).isEqualTo("AI_NOT_CONFIGURED");
                });
        verifyNoInteractions(chatClient, courses);
    }

    @Test
    void generatesPreviewByReusingImportChain() {
        when(chatClient.complete(anyString(), anyString())).thenReturn(SAMPLE_TEXT);

        ImportPreview preview = service("test-key").generate(TEACHER, 7L, request("SINGLE", 3, null, null));

        assertThat(preview.warnings()).isEmpty();
        assertThat(preview.items()).hasSize(3);
        assertThat(preview.items()).allSatisfy(item -> assertThat(item.errors()).isEmpty());

        var first = preview.items().get(0).question();
        assertThat(first.type()).isEqualTo("SINGLE");
        assertThat(first.score()).isEqualTo("2.50");
        assertThat(first.correctAnswer()).containsExactly("A");

        var second = preview.items().get(1).question();
        assertThat(second.type()).isEqualTo("MULTIPLE");
        assertThat(second.score()).isEqualTo("4.00");
        assertThat(second.correctAnswer()).containsExactly("A", "C", "D");

        var third = preview.items().get(2).question();
        assertThat(third.type()).isEqualTo("JUDGMENT");
        assertThat(third.score()).isEqualTo("2.00");
        assertThat(third.options()).extracting(o -> o.key() + ":" + o.text())
                .containsExactly("A:正确", "B:错误");
        assertThat(third.correctAnswer()).containsExactly("A");

        verify(courses).teacherDetail(TEACHER, 7L);
    }

    @Test
    void promptContainsTopicTypeCountDifficultyAndScore() {
        when(chatClient.complete(anyString(), anyString())).thenReturn(SAMPLE_TEXT);

        service("test-key").generate(TEACHER, 7L,
                request("MULTIPLE", 10, "MEDIUM", new BigDecimal("3.50")));

        ArgumentCaptor<String> systemCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> userCaptor = ArgumentCaptor.forClass(String.class);
        verify(chatClient).complete(systemCaptor.capture(), userCaptor.capture());

        assertThat(systemCaptor.getValue())
                .contains("【单选】", "【多选】", "【判断】")
                .contains("只输出题目本身");
        assertThat(userCaptor.getValue())
                .contains("主题：Java 基础")
                .contains("题型：多选")
                .contains("题目数量：10 道")
                .contains("难度：中等")
                .contains("分值：每道题分值固定为 3.5 分");
    }

    @Test
    void missingCountDefaultsToFiveInPrompt() {
        when(chatClient.complete(anyString(), anyString())).thenReturn(SAMPLE_TEXT);

        service("test-key").generate(TEACHER, 7L, request("JUDGMENT", null, "EASY", null));

        ArgumentCaptor<String> userCaptor = ArgumentCaptor.forClass(String.class);
        verify(chatClient).complete(anyString(), userCaptor.capture());
        assertThat(userCaptor.getValue()).contains("题目数量：5 道").contains("难度：简单");
    }

    @Test
    void aiOutputErrorsSurfacePerItemInPreview() {
        when(chatClient.complete(anyString(), anyString())).thenReturn("""
                【单选】测试题干
                A. 甲
                B. 乙
                答案：Z""");

        ImportPreview preview = service("test-key").generate(TEACHER, 7L, request("SINGLE", 1, null, null));

        assertThat(preview.items()).hasSize(1);
        assertThat(preview.items().get(0).question()).isNull();
        assertThat(preview.items().get(0).errors())
                .anyMatch(message -> message.contains("标准答案包含未知或重复选项"));
    }

    @Test
    void emptyAiResponseReturns502() {
        when(chatClient.complete(anyString(), anyString())).thenReturn("   ");

        assertThatThrownBy(() -> service("test-key").generate(TEACHER, 7L, request("SINGLE", 5, null, null)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.getCode()).isEqualTo("AI_EMPTY_RESPONSE");
                });
        verify(courses, never()).teacherDetail(any(), anyLong());
    }
}
