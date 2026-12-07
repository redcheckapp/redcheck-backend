package com.redcheck.backend.dto.response;

import lombok.Builder;

import java.time.LocalDateTime;

// What redcheck-mcp needs to check a token: whose it is and whether the
// account is a (read-only) demo one.
@Builder
public record McpTokenCurrentResponseDTO(
        Long id,
        String name,
        String username,
        boolean demo,
        LocalDateTime expiresAt
) {}
