package com.rongwang.auth.web;

import com.rongwang.auth.model.UserAccount;
import com.rongwang.auth.model.UserRole;
import com.rongwang.auth.model.UserStatus;
import com.rongwang.auth.repository.UserAccountRepository;
import com.rongwang.auth.service.AuthService;
import com.rongwang.auth.session.SessionAuthInterceptor;
import com.rongwang.common.exception.GlobalExceptionHandler;
import com.rongwang.config.WebMvcConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({
        GlobalExceptionHandler.class,
        SessionAuthInterceptor.class,
        WebMvcConfig.class,
        AuthService.class,
        AuthControllerWebTests.TestAuthConfiguration.class
})
class AuthControllerWebTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void loginCreatesSessionAndCurrentUserCanReadIt() throws Exception {
        MockHttpSession session = (MockHttpSession) mockMvc.perform(post("/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"student001","password":"StudentPassword123!"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.role").value("STUDENT"))
                .andReturn()
                .getRequest()
                .getSession(false);

        mockMvc.perform(get("/v1/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value("7"))
                .andExpect(jsonPath("$.data.username").value("student001"));
    }

    @Test
    void logoutInvalidatesSession() throws Exception {
        MockHttpSession session = login();

        mockMvc.perform(post("/v1/auth/logout").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"));

        org.assertj.core.api.Assertions.assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void unauthenticatedRequestUsesUnifiedErrorResponse() throws Exception {
        mockMvc.perform(get("/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("请先登录"));
    }

    @Test
    void validationErrorUsesUnifiedErrorResponse() throws Exception {
        mockMvc.perform(post("/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"","password":"StudentPassword123!"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("请输入账号"));
    }

    @Test
    void malformedJsonUsesUnifiedErrorResponse() throws Exception {
        mockMvc.perform(post("/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST_BODY"))
                .andExpect(jsonPath("$.message").value("请求体格式不正确"));
    }

    @Test
    void registerCreatesAccountAndSession() throws Exception {
        MockHttpSession session = (MockHttpSession) mockMvc.perform(post("/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"new_student","displayName":"新同学","password":"secret123","role":"STUDENT"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.username").value("new_student"))
                .andExpect(jsonPath("$.data.role").value("STUDENT"))
                .andReturn()
                .getRequest()
                .getSession(false);

        mockMvc.perform(get("/v1/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("new_student"));
    }

    @Test
    void duplicateRegisterIsRejected() throws Exception {
        mockMvc.perform(post("/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"student001","displayName":"重复账号","password":"secret123","role":"STUDENT"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("USERNAME_TAKEN"))
                .andExpect(jsonPath("$.message").value("该账号已被注册，请更换账号"));
    }

    @Test
    void registerWithWeakPasswordIsRejected() throws Exception {
        mockMvc.perform(post("/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"new_student","displayName":"新同学","password":"12345","role":"STUDENT"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("密码长度须为 6-100 位"));
    }

    @Test
    void registerWithBlankRoleIsRejected() throws Exception {
        mockMvc.perform(post("/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"new_student","displayName":"新同学","password":"secret123","role":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("请选择角色"));
    }

    @Test
    void registerWithInvalidRoleIsRejected() throws Exception {
        mockMvc.perform(post("/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"new_student","displayName":"新同学","password":"secret123","role":"ADMIN"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ROLE"))
                .andExpect(jsonPath("$.message").value("角色仅支持 TEACHER 或 STUDENT"));
    }

    private MockHttpSession login() throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"student001","password":"StudentPassword123!"}
                                """))
                .andExpect(status().isOk())
                .andReturn()
                .getRequest()
                .getSession(false);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestAuthConfiguration {

        @Bean
        PasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder(4);
        }

        @Bean
        UserAccountRepository userAccountRepository(PasswordEncoder passwordEncoder) {
            java.util.Map<String, UserAccount> accounts = new java.util.HashMap<>();
            UserAccount account = new UserAccount();
            account.setId(7L);
            account.setUsername("student001");
            account.setPasswordHash(passwordEncoder.encode("StudentPassword123!"));
            account.setDisplayName("陈同学");
            account.setStudentNo("20260001");
            account.setRole(UserRole.STUDENT);
            account.setStatus(UserStatus.ACTIVE);
            accounts.put(account.getUsername(), account);
            return new UserAccountRepository() {
                @Override
                public Optional<UserAccount> findByUsername(String username) {
                    return Optional.ofNullable(accounts.get(username));
                }

                @Override
                public void save(UserAccount newAccount) {
                    if (newAccount.getId() == null) {
                        newAccount.setId(100L + accounts.size());
                    }
                    accounts.put(newAccount.getUsername(), newAccount);
                }
            };
        }
    }
}
