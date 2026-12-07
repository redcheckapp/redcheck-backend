package com.redcheck.backend.dto.response;

import lombok.Builder;

import java.time.LocalDateTime;

// The only response that carries the plain token, once, on creation.
@Builder
public record McpTokenCreatedResponseDTO(
        Long id,
        String name,
        String token,
        LocalDateTime createdAt,
        LocalDateTime expiresAt
) {}
