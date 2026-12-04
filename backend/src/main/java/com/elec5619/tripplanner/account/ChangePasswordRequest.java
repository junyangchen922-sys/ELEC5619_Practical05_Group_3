package com.elec5619.tripplanner.account;

import com.elec5619.tripplanner.validation.PasswordLength;
import com.elec5619.tripplanner.validation.PasswordRules;
import jakarta.validation.constraints.NotBlank;

public record ChangePasswordRequest(
        @NotBlank @PasswordLength(min = 0) String currentPassword,
        @NotBlank @PasswordLength String newPassword,
        @NotBlank @PasswordLength String confirmPassword) {
    public ChangePasswordRequest {
        currentPassword = PasswordRules.normalize(currentPassword);
        newPassword = PasswordRules.normalize(newPassword);
        confirmPassword = PasswordRules.normalize(confirmPassword);
    }
}
