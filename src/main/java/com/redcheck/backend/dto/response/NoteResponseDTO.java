package com.redcheck.backend.dto.response;

import lombok.Builder;

import java.time.LocalDateTime;

@Builder
public record NoteResponseDTO(
        Long id,
        String content,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}
