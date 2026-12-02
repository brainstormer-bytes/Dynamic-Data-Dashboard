package com.axlero.dashboard.Criteria_API.authentication.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Optional;

public class StrongPasswordValidator implements ConstraintValidator<StrongPassword, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true; // @NotBlank reports it, so the client does not get two messages for one field
        }
        Optional<String> problem = PasswordPolicy.check(value);
        if (problem.isEmpty()) {
            return true;
        }
        // The messages are fixed strings without { } or $, so they are safe as a message template.
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(problem.get()).addConstraintViolation();
        return false;
    }
}
