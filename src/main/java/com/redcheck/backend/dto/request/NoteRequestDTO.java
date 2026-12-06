package com.redcheck.backend.dto.request;

import com.redcheck.backend.entity.Note;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Builder
public record NoteRequestDTO(
        @NotBlank(message = "Content is required")
        @Size(max = Note.MAX_CONTENT_LENGTH, message = "Content must not exceed 5000 characters")
        String content
) {}
