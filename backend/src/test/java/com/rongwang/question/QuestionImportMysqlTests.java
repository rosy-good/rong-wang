package com.rongwang.question;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rongwang.auth.model.UserRole;
import com.rongwang.auth.session.*;
import com.rongwang.course.dto.CourseDtos.CreateRequest;
import com.rongwang.course.service.CourseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named = "COURSE_TEST_DB_URL", matches = ".+")
class QuestionImportMysqlTests {
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String url = System.getenv("COURSE_TEST_DB_URL");
        if (!url.matches("jdbc:mysql://[^/]+/rongwang_test(\\?.*)?"))
            throw new IllegalArgumentException("题库导入集成测试必须使用 rongwang_test");
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("COURSE_TEST_DB_USERNAME", "root"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("COURSE_TEST_DB_PASSWORD", ""));
    }
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired CourseService courses;
    LoginUser teacher, otherTeacher, student;
    String courseId;

    @BeforeEach
    void setup() {
        teacher = account(UserRole.TEACHER);
        otherTeacher = account(UserRole.TEACHER);
        student = account(UserRole.STUDENT);
        courseId = courses.create(teacher, new CreateRequest("导入测试课程", null)).id();
    }
    private LoginUser account(UserRole role) {
        String name = "i_" + UUID.randomUUID().toString().replace("-", "");
        // 占位账号不用于登录；登录密码验证由认证测试覆盖。
        jdbc.update("INSERT INTO rw_user(username,password_hash,display_name,role) VALUES (?,?,?,?)",
                name, "unused-test-hash", "导入测试", role.name());
        return new LoginUser(jdbc.queryForObject("SELECT id FROM rw_user WHERE username=?", Long.class, name),
                name, "导入测试", role);
    }
    private MockHttpSession session(LoginUser user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER, user);
        return session;
    }
    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, LoginUser user) {
        MockHttpSession session = session(user);
        return request.session(session).header("X-CSRF-Token", CsrfProtection.token(session));
    }
    private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, Object value) throws Exception {
        return request.contentType("application/json").content(json.writeValueAsString(value));
    }
    private String previewUrl() { return "/v1/teacher/courses/" + courseId + "/questions/import/preview"; }
    private String importUrl() { return "/v1/teacher/courses/" + courseId + "/questions/import"; }
    private long count() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM rw_question WHERE course_id=?", Long.class, courseId);
    }
    private static Map<String, Object> valid() {
        Map<String, Object> result = new HashMap<>();
        result.put("type", "SINGLE");
        result.put("stem", "Java 基本类型有哪些？");
        result.put("options", List.of(Map.of("key", "A", "text", "int"), Map.of("key", "B", "text", "String")));
        result.put("correctAnswer", List.of("A"));
        result.put("score", "2.50");
        result.put("explanation", "int 是基本类型");
        return result;
    }

    @Test
    void previewParsesAndNormalizesWithoutSaving() throws Exception {
        String text = """
                【单选】Java 语言中，以下哪个是基本数据类型？
                A. int
                B. String
                答案：A
                分值：2.50

                【判断】HTTP 是无状态协议。
                答案：正确

                【多选】以下哪些属于关系型数据库？
                A. MySQL
                B. Redis
                C. PostgreSQL
                答案：A、C
                """;
        JsonNode data = json.readTree(mvc.perform(as(body(post(previewUrl()), Map.of("text", text)), teacher))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(data.path("warnings").isEmpty()).isTrue();
        assertThat(data.path("items").size()).isEqualTo(3);
        JsonNode first = data.path("items").get(0);
        assertThat(first.path("index").asInt()).isEqualTo(1);
        assertThat(first.path("errors").isEmpty()).isTrue();
        assertThat(first.path("question").path("type").asText()).isEqualTo("SINGLE");
        assertThat(first.path("question").path("score").asText()).isEqualTo("2.50");
        JsonNode judgment = data.path("items").get(1);
        assertThat(judgment.path("question").path("options").toString())
                .isEqualTo("[{\"key\":\"A\",\"text\":\"正确\"},{\"key\":\"B\",\"text\":\"错误\"}]");
        assertThat(judgment.path("question").path("correctAnswer").get(0).asText()).isEqualTo("A");
        assertThat(judgment.path("question").path("score").asText()).isEqualTo("2.00");
        JsonNode multiple = data.path("items").get(2);
        assertThat(multiple.path("question").path("correctAnswer").toString()).isEqualTo("[\"A\",\"C\"]");
        assertThat(multiple.path("question").path("score").asText()).isEqualTo("4.00");
        assertThat(count()).isZero();
    }

    @Test
    void previewReportsPerItemErrorsAndGlobalWarningsWithoutSaving() throws Exception {
        String text = """
                这是题目前的说明
                【单选】合法题目
                A. x
                B. y
                答案：A

                【单选】缺答案的题目
                A. x
                B. y

                【判断】答案写错的判断题
                答案：也许
                """;
        JsonNode data = json.readTree(mvc.perform(as(body(post(previewUrl()), Map.of("text", text)), teacher))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(data.path("warnings").get(0).asText()).contains("位于题目标记之前");
        assertThat(data.path("items").get(0).path("errors").isEmpty()).isTrue();
        assertThat(data.path("items").get(0).path("question").path("stem").asText()).isEqualTo("合法题目");
        JsonNode second = data.path("items").get(1);
        assertThat(second.path("question").isNull()).isTrue();
        assertThat(second.path("errors").get(0).asText()).contains("缺少答案行");
        JsonNode third = data.path("items").get(2);
        assertThat(third.path("question").isNull()).isTrue();
        assertThat(third.path("errors").get(0).asText()).contains("判断题答案应为");
        assertThat(count()).isZero();
    }

    @Test
    void importSavesAllValidItemsAndReturnsCount() throws Exception {
        Map<String, Object> single = valid();
        Map<String, Object> multiple = valid();
        multiple.put("type", "MULTIPLE");
        multiple.put("options", List.of(Map.of("key", "A", "text", "int"), Map.of("key", "B", "text", "String"),
                Map.of("key", "C", "text", "long")));
        multiple.put("correctAnswer", List.of("C", "A"));
        multiple.put("score", "4.00");
        Map<String, Object> judgment = valid();
        judgment.put("type", "JUDGMENT");
        judgment.put("options", List.of(Map.of("key", "A", "text", "正确"), Map.of("key", "B", "text", "错误")));
        judgment.put("correctAnswer", List.of("B"));
        judgment.put("score", "0.01");
        mvc.perform(as(body(post(importUrl()), Map.of("items", List.of(single, multiple, judgment))), teacher))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.created").value(3));
        assertThat(count()).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT score FROM rw_question WHERE course_id=? AND type='MULTIPLE'",
                BigDecimal.class, courseId)).isEqualByComparingTo("4.00");
        assertThat(jdbc.queryForObject(
                "SELECT correct_answer_json FROM rw_question WHERE course_id=? AND type='MULTIPLE'",
                String.class, courseId)).contains("\"A\"").contains("\"C\"");
    }

    @Test
    void importRejectsWholeBatchWhenAnyItemInvalid() throws Exception {
        Map<String, Object> good = valid();
        Map<String, Object> bad = valid();
        bad.put("score", "1.001");
        String response = mvc.perform(as(body(post(importUrl()), Map.of("items", List.of(good, bad))), teacher))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("IMPORT_INVALID_ITEMS"))
                .andReturn().getResponse().getContentAsString();
        JsonNode data = json.readTree(response).path("data");
        assertThat(data.size()).isEqualTo(1);
        assertThat(data.get(0).path("index").asInt()).isEqualTo(2);
        assertThat(data.get(0).path("message").asText()).contains("分值");
        assertThat(count()).isZero();
    }

    @Test
    void importAndPreviewRequireCsrfToken() throws Exception {
        mvc.perform(body(post(previewUrl()), Map.of("text", "【单选】x\nA. y\nB. z\n答案：A")).session(session(teacher)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mvc.perform(body(post(importUrl()), Map.of("items", List.of(valid()))).session(session(teacher)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        assertThat(count()).isZero();
    }

    @Test
    void studentCannotImportAndOtherTeachersCourseIsInvisible() throws Exception {
        mvc.perform(as(body(post(previewUrl()), Map.of("text", "【单选】x\nA. y\nB. z\n答案：A")), student))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(as(body(post(importUrl()), Map.of("items", List.of(valid()))), student))
                .andExpect(status().isForbidden());
        mvc.perform(as(body(post(previewUrl()), Map.of("text", "【单选】x\nA. y\nB. z\n答案：A")), otherTeacher))
                .andExpect(status().isNotFound());
        mvc.perform(as(body(post(importUrl()), Map.of("items", List.of(valid()))), otherTeacher))
                .andExpect(status().isNotFound());
        assertThat(count()).isZero();
    }

    @Test
    void importOverLimitAndEmptyBodiesReturnValidationErrors() throws Exception {
        mvc.perform(as(body(post(importUrl()), Map.of("items", Collections.nCopies(101, valid()))), teacher))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("一次最多导入 100 道题"));
        mvc.perform(as(body(post(importUrl()), Map.of("items", List.of())), teacher))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("题目列表不能为空"));
        mvc.perform(as(body(post(previewUrl()), Map.of("text", "")), teacher))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("请粘贴题目文本"));
        assertThat(count()).isZero();
    }
}
