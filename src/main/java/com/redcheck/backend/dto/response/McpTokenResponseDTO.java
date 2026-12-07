package com.redcheck.backend.dto.response;

import lombok.Builder;

import java.time.LocalDateTime;

// Never carries the token or its hash.
@Builder
public record McpTokenResponseDTO(
        Long id,
        String name,
        LocalDateTime createdAt,
        LocalDateTime lastUsedAt,
        LocalDateTime expiresAt
) {}
