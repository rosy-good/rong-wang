package com.rongwang.auth.service;

import com.rongwang.auth.dto.RegisterRequest;
import com.rongwang.auth.model.UserAccount;
import com.rongwang.auth.model.UserRole;
import com.rongwang.auth.model.UserStatus;
import com.rongwang.auth.repository.UserAccountRepository;
import com.rongwang.auth.session.LoginUser;
import com.rongwang.common.exception.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthServiceTests {

    private static final String RAW_PASSWORD = "TestPassword123!";

    private UserAccount activeAccount;
    private AuthService authService;
    private InMemoryUserAccountRepository repository;
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        activeAccount = account(UserStatus.ACTIVE, passwordEncoder.encode(RAW_PASSWORD));
        repository = new InMemoryUserAccountRepository();
        repository.accounts.put("teacher001", activeAccount);
        authService = new AuthService(repository, passwordEncoder);
    }

    @Test
    void activeAccountWithCorrectPasswordCanLogin() {
        LoginUser user = authService.login(" teacher001 ", RAW_PASSWORD);

        assertThat(user.id()).isEqualTo(1L);
        assertThat(user.role()).isEqualTo(UserRole.TEACHER);
        assertThat(user.displayName()).isEqualTo("林老师");
    }

    @Test
    void wrongPasswordIsRejected() {
        assertThatThrownBy(() -> authService.login("teacher001", "wrong-password"))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(401);
                    assertThat(exception.getCode()).isEqualTo("INVALID_CREDENTIALS");
                });
    }

    @Test
    void unknownAccountIsRejected() {
        assertThatThrownBy(() -> authService.login("missing", RAW_PASSWORD))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.getCode()).isEqualTo("INVALID_CREDENTIALS"));
    }

    @Test
    void disabledAccountCannotLogin() {
        activeAccount.setStatus(UserStatus.DISABLED);

        assertThatThrownBy(() -> authService.login("teacher001", RAW_PASSWORD))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(403);
                    assertThat(exception.getCode()).isEqualTo("ACCOUNT_DISABLED");
                });
    }

    @Test
    void registerCreatesActiveAccountWithTrimmedFieldsAndHashedPassword() {
        LoginUser user = authService.register(new RegisterRequest(
                " new_teacher ", " 演示教师 ", "secret123", "TEACHER"));

        assertThat(user.id()).isNotNull();
        assertThat(user.username()).isEqualTo("new_teacher");
        assertThat(user.displayName()).isEqualTo("演示教师");
        assertThat(user.role()).isEqualTo(UserRole.TEACHER);

        UserAccount saved = repository.accounts.get("new_teacher");
        assertThat(saved).isNotNull();
        assertThat(saved.getPasswordHash()).isNotEqualTo("secret123");
        assertThat(passwordEncoder.matches("secret123", saved.getPasswordHash())).isTrue();
        assertThat(saved.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(saved.getStudentNo()).isNull();
    }

    @Test
    void registerWithTakenUsernameIsRejected() {
        assertThatThrownBy(() -> authService.register(new RegisterRequest(
                "teacher001", "张三", "secret123", "STUDENT")))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(409);
                    assertThat(exception.getCode()).isEqualTo("USERNAME_TAKEN");
                });
    }

    @Test
    void registerWithInvalidRoleIsRejected() {
        assertThatThrownBy(() -> authService.register(new RegisterRequest(
                "someone", "张三", "secret123", "ADMIN")))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(400);
                    assertThat(exception.getCode()).isEqualTo("INVALID_ROLE");
                });
    }

    private UserAccount account(UserStatus status, String passwordHash) {
        UserAccount account = new UserAccount();
        account.setId(1L);
        account.setUsername("teacher001");
        account.setPasswordHash(passwordHash);
        account.setDisplayName("林老师");
        account.setRole(UserRole.TEACHER);
        account.setStatus(status);
        return account;
    }

    private static final class InMemoryUserAccountRepository implements UserAccountRepository {

        private final Map<String, UserAccount> accounts = new HashMap<>();

        @Override
        public Optional<UserAccount> findByUsername(String username) {
            return Optional.ofNullable(accounts.get(username));
        }

        @Override
        public void save(UserAccount account) {
            if (account.getId() == null) {
                account.setId(100L + accounts.size());
            }
            accounts.put(account.getUsername(), account);
        }
    }
}
