package com.redcheck.backend.dto.response;

import com.redcheck.backend.entity.Task;

import java.time.LocalDateTime;
import java.util.List;

// What a day snapshot stores (as JSON in DaySnapshot.payload) and serves.
// Everything is a copy: renaming a subject or editing a task later never
// changes a stored snapshot. Schema version: DaySnapshot.SCHEMA_VERSION.
public record DaySnapshotPayload(Summary summary, List<SnapshotSubject> subjects) {

    public enum TaskStatus {
        // Completed during the day.
        COMPLETED,
        // Still pending at the end of the day, deadline not passed.
        PENDING,
        // Still pending at the end of the day, with a deadline before it ended.
        OVERDUE
    }

    // total = completed + pending + overdue.
    public record Summary(int total, int completed, int pending, int overdue) {
    }

    public record SnapshotSubject(Long id, String name, boolean archived, List<SnapshotTask> tasks) {
    }

    public record SnapshotTask(
            Long id,
            String title,
            String description,
            Task.Priority priority,
            LocalDateTime deadline,
            LocalDateTime completedDate,
            boolean recurring,
            TaskStatus status
    ) {
    }
}
