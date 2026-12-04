package com.elec5619.tripplanner.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import com.elec5619.tripplanner.validation.PasswordLength;
import java.util.Locale;
import jakarta.validation.constraints.NotBlank;

public class LoginRequest {

    @NotBlank(message = "must not be blank")
    @Email(message = "must be valid")
    @Size(max = 255, message = "must not exceed 255 characters")
    private String email;

    @NotBlank(message = "must not be blank")
    @PasswordLength(min = 0, message = "must not contain whitespace or exceed 72 UTF-8 bytes")
    private String password;

    public LoginRequest() {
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
}
