package com.redcheck.backend.dto.request;

import com.redcheck.backend.entity.McpToken;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Builder
public record McpTokenRequestDTO(
        @NotBlank(message = "Name is required")
        @Size(max = McpToken.MAX_NAME_LENGTH, message = "Name must not exceed 100 characters")
        String name
) {}
