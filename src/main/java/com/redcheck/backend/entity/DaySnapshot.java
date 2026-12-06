package com.redcheck.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDate;
import java.time.LocalDateTime;

// How a user's task list ended on one day, stored once and never changed.
// Immutable by construction: @Immutable (Hibernate ignores any update),
// every column updatable = false, no setters, and DaySnapshotRepository
// exposes no update or delete. The only way a row goes away is deleting
// the user's account (ON DELETE CASCADE, no collection on User).
@Entity
@Immutable
@Table(name = "day_snapshot", uniqueConstraints = @UniqueConstraint(
        name = "uk_day_snapshot_user_date", columnNames = {"user_id", "snapshot_date"}))
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString(exclude = {"user", "payload"})
public class DaySnapshot {

    public enum Source {
        // Captured by the nightly job right after the day ended.
        LIVE,
        // Rebuilt later from current data (days before the feature existed,
        // or a night the job missed). An approximation, and shown as such.
        RECONSTRUCTED
    }

    public static final int SCHEMA_VERSION = 1;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "snapshot_date", nullable = false, updatable = false)
    private LocalDate snapshotDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private Source source;

    @Column(name = "captured_at", nullable = false, updatable = false)
    private LocalDateTime capturedAt;

    @Column(name = "schema_version", nullable = false, updatable = false)
    private int schemaVersion;

    // DaySnapshotPayload as JSON: a copy of everything shown, never a
    // reference to live rows, so later edits can't reach it.
    @Column(nullable = false, updatable = false, columnDefinition = "LONGTEXT")
    private String payload;
}
