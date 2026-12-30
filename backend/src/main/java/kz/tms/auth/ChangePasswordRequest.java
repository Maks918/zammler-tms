package kz.tms.auth;

import jakarta.validation.constraints.NotBlank;

public record ChangePasswordRequest(
        @NotBlank(message = "Укажите текущий пароль") String currentPassword,
        @ValidPassword String newPassword) {
}
