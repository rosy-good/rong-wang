package com.rongwang.auth.service;

import com.rongwang.auth.dto.RegisterRequest;
import com.rongwang.auth.model.UserAccount;
import com.rongwang.auth.model.UserRole;
import com.rongwang.auth.model.UserStatus;
import com.rongwang.auth.repository.UserAccountRepository;
import com.rongwang.auth.session.LoginUser;
import com.rongwang.common.exception.ApiException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class AuthService {

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(
            UserAccountRepository userAccountRepository,
            PasswordEncoder passwordEncoder) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public LoginUser login(String username, String rawPassword) {
        UserAccount account = userAccountRepository.findByUsername(username.trim())
                .orElseThrow(() -> invalidCredentials());

        if (account.getStatus() == UserStatus.DISABLED) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_DISABLED",
                    "该账号已禁用，请联系平台维护者");
        }
        if (!passwordEncoder.matches(rawPassword, account.getPasswordHash())) {
            throw invalidCredentials();
        }
        return LoginUser.from(account);
    }

    public LoginUser register(RegisterRequest request) {
        String username = request.username().trim();
        if (userAccountRepository.findByUsername(username).isPresent()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "USERNAME_TAKEN",
                    "该账号已被注册，请更换账号");
        }
        UserRole role;
        try {
            role = UserRole.valueOf(request.role());
        } catch (IllegalArgumentException e) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_ROLE",
                    "角色仅支持 TEACHER 或 STUDENT");
        }
        UserAccount account = new UserAccount();
        account.setUsername(username);
        account.setDisplayName(request.displayName().trim());
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setStudentNo(null);
        account.setRole(role);
        account.setStatus(UserStatus.ACTIVE);
        account.setCreatedAt(LocalDateTime.now());
        account.setUpdatedAt(LocalDateTime.now());
        try {
            userAccountRepository.save(account);
        } catch (DuplicateKeyException e) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "USERNAME_TAKEN",
                    "该账号已被注册，请更换账号");
        }
        return LoginUser.from(account);
    }

    private ApiException invalidCredentials() {
        return new ApiException(
                HttpStatus.UNAUTHORIZED,
                "INVALID_CREDENTIALS",
                "账号或密码不正确");
    }
}
