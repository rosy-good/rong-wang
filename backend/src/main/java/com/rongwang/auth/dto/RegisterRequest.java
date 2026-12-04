package com.rongwang.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "请输入账号")
        @Size(max = 50, message = "账号长度不能超过 50 个字符")
        String username,
        @NotBlank(message = "请输入显示名")
        @Size(max = 50, message = "显示名长度不能超过 50 个字符")
        String displayName,
        @NotBlank(message = "请输入密码")
        @Size(min = 6, max = 100, message = "密码长度须为 6-100 位")
        String password,
        @NotBlank(message = "请选择角色")
        String role) {
}
