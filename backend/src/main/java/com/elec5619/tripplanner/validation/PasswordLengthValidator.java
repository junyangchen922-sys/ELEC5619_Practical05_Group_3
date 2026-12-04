package com.elec5619.tripplanner.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.nio.charset.StandardCharsets;

public class PasswordLengthValidator implements ConstraintValidator<PasswordLength, String> {
    private int minimum;
    @Override public void initialize(PasswordLength rule) { minimum = rule.min(); }
    @Override public boolean isValid(String value, ConstraintValidatorContext context) {
        // Required/blank validation is handled by NotBlank.
        return value == null || value.isBlank() ||
                (!PasswordRules.containsWhitespace(value) && value.codePointCount(0, value.length()) >= minimum &&
                 value.getBytes(StandardCharsets.UTF_8).length <= 72);
    }
}
