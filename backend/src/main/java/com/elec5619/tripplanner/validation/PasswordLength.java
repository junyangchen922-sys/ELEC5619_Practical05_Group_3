package com.elec5619.tripplanner.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.*;

@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = PasswordLengthValidator.class)
public @interface PasswordLength {
    String message() default "must contain at least 6 characters without whitespace and no more than 72 UTF-8 bytes";
    int min() default 6;
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
