package com.ticketbooking.user.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;

public record RegisterRequest(
        @NotBlank(message = "email is required")
        @Email(message = "email must be a valid email address")
        String email,

        @NotBlank(message = "password is required")
        @Size(min = 8, max = 72, message = "password must be between 8 and 72 characters")
        String password,

        @NotBlank(message = "fullName is required")
        @Size(min = 2, max = 100, message = "fullName must be between 2 and 100 characters")
        String fullName) {

    public RegisterRequest {
        email = normalizeEmail(email);
        fullName = fullName == null ? null : fullName.trim();
    }

    static String normalizeEmail(String email) {
        if (email == null) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
