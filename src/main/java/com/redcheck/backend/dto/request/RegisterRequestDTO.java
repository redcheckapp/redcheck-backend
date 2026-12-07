package com.redcheck.backend.dto.request;

import com.redcheck.backend.util.PasswordRules;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;

// Spec: specs/register-validation.md. Usernames never contain "@": login
// takes an email or a username in the same field, so a username must never
// look like an email.
@Builder
public record RegisterRequestDTO(
        @NotBlank(message = "Username is required")
        @Size(min = 3, max = 30, message = "Username must be 3 to 30 characters long")
        @Pattern(regexp = "^[A-Za-z0-9._-]*$",
                message = "Username may only contain letters, digits, dots, underscores and hyphens")
        String username,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be a valid email address")
        @Size(max = 254, message = "Email must not exceed 254 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = PasswordRules.MIN_LENGTH, max = PasswordRules.MAX_LENGTH,
                message = "Password must be 8 to 72 characters long")
        String password
) {}
