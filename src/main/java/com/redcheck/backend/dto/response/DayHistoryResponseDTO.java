package com.redcheck.backend.dto.response;

import com.redcheck.backend.entity.DaySnapshot;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Builder
public record DayHistoryResponseDTO(
        LocalDate date,
        DaySnapshot.Source source,
        LocalDateTime capturedAt,
        DaySnapshotPayload.Summary summary,
        List<DaySnapshotPayload.SnapshotSubject> subjects
) {}
