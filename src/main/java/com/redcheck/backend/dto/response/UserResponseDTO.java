package com.redcheck.backend.dto.response;

import com.redcheck.backend.entity.User;
import lombok.Builder;

@Builder
public record UserResponseDTO(
        String username,
        String alias,
        String email,
        boolean hasPassword,
        // Whether to show the developer dashboard entry point. Cosmetic only —
        // /admin/** is enforced server-side regardless (see SecurityConfig).
        boolean isAdmin,
        // Null = never chose.
        User.UiStyle uiStyle,
        User.UiLayout uiLayout
) {}