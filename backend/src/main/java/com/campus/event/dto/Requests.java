package com.campus.event.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class Requests {

    private Requests() {
    }

    public record LoginRequest(
            @NotBlank(message = "请输入用户名") @Size(max = 50, message = "用户名过长") String username,
            @NotBlank(message = "请输入密码") @Size(max = 100, message = "密码过长") String password
    ) {
    }

    public record CreateUserRequest(String username, String password, String role, Integer grade) {
    }

    public record UpdateUserRequest(String username, Integer grade, Boolean enabled) {
    }

    public record ResetPasswordRequest(String password) {
    }

    public record ChangePasswordRequest(String currentPassword, String newPassword) {
    }
}
