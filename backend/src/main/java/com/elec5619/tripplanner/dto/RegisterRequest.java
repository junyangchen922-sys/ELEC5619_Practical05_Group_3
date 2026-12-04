package com.elec5619.tripplanner.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import com.elec5619.tripplanner.validation.PasswordLength;
import java.util.Locale;
import jakarta.validation.constraints.NotBlank;

public class RegisterRequest {

    @NotBlank(message = "must not be blank")
    @Email(message = "must be valid")
    @Size(max = 255, message = "must not exceed 255 characters")
    private String email;

    @NotBlank(message = "must not be blank")
    @PasswordLength
    private String password;

    @Size(max = 100, message = "must not exceed 100 characters")
    private String displayName;

    public RegisterRequest() {
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = com.elec5619.tripplanner.validation.PasswordRules.normalize(password);
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName == null || displayName.trim().isEmpty()
                ? null : displayName.trim();
    }
}
