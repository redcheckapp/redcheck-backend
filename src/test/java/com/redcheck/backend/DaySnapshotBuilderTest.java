package com.redcheck.backend;

import com.redcheck.backend.dto.response.DaySnapshotPayload;
import com.redcheck.backend.dto.response.DaySnapshotPayload.SnapshotSubject;
import com.redcheck.backend.dto.response.DaySnapshotPayload.SnapshotTask;
import com.redcheck.backend.dto.response.DaySnapshotPayload.TaskStatus;
import com.redcheck.backend.entity.RecurringTask;
import com.redcheck.backend.entity.Subject;
import com.redcheck.backend.entity.Task;
import com.redcheck.backend.service.DaySnapshotBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Unitary Tests - DaySnapshotBuilder")
class DaySnapshotBuilderTest {

    // Day D under test: 2026-12-03. S = 03 00:00, E = 04 00:00.
    private static final LocalDate DAY = LocalDate.of(2026, 12, 3);
    private static final LocalDateTime DAY_NOON = DAY.atTime(12, 0);
    private static final LocalDateTime DAY_BEFORE = DAY.minusDays(1).atTime(12, 0);
    private static final LocalDateTime DAY_AFTER = DAY.plusDays(1).atTime(12, 0);
    private static final LocalDateTime NEXT_MIDNIGHT = DAY.plusDays(1).atStartOfDay();

    private Subject maths;
    private Subject history;

    @BeforeEach
    void setUp() {
        maths = Subject.builder().id(1L).name("Maths").build();
        history = Subject.builder().id(2L).name("History").build();
    }

    private Task.TaskBuilder task(long id, Subject subject) {
        return Task.builder().id(id).title("task " + id).subject(subject).assignedDate(DAY_BEFORE);
    }

    private static DaySnapshotPayload build(List<Subject> subjects, List<Task> tasks, boolean includeEmpty) {
        return DaySnapshotBuilder.build(DAY, subjects, tasks, includeEmpty);
    }

    private static List<Long> taskIds(DaySnapshotPayload payload) {
        return payload.subjects().stream()
                .flatMap(s -> s.tasks().stream())
                .map(SnapshotTask::id)
                .toList();
    }

    private static SnapshotTask only(DaySnapshotPayload payload) {
        List<SnapshotTask> tasks = payload.subjects().stream().flatMap(s -> s.tasks().stream()).toList();
        assertEquals(1, tasks.size());
        return tasks.get(0);
    }

    @Nested
    @DisplayName("Which tasks are on the list")
    class InclusionTests {

        @Test
        @DisplayName("A task created after the day ended is left out")
        void createdAfterDay_IsExcluded() {
            Task later = task(1, maths).assignedDate(DAY_AFTER).build();

            assertTrue(taskIds(build(List.of(maths), List.of(later), false)).isEmpty());
        }

        @Test
        @DisplayName("A routine task generated at the next midnight is left out")
        void routineGeneratedAtNextMidnight_IsExcluded() {
            Task generated = task(1, maths)
                    .assignedDate(NEXT_MIDNIGHT)
                    .recurringTask(RecurringTask.builder().id(9L).build())
                    .build();

            assertTrue(taskIds(build(List.of(maths), List.of(generated), false)).isEmpty());
        }

        @Test
        @DisplayName("A task created during the day is included")
        void createdDuringDay_IsIncluded() {
            Task created = task(1, maths).assignedDate(DAY_NOON).build();

            assertEquals(List.of(1L), taskIds(build(List.of(maths), List.of(created), false)));
        }

        @Test
        @DisplayName("A task deleted before the day ended is left out")
        void deletedDuringDay_IsExcluded() {
            Task deleted = task(1, maths).deleted(true).deletedAt(DAY_NOON).build();

            assertTrue(taskIds(build(List.of(maths), List.of(deleted), false)).isEmpty());
        }

        @Test
        @DisplayName("A task deleted after the day is still on that day's list")
        void deletedAfterDay_IsIncluded() {
            Task deleted = task(1, maths).deleted(true).deletedAt(DAY_AFTER).build();

            assertEquals(List.of(1L), taskIds(build(List.of(maths), List.of(deleted), false)));
        }

        @Test
        @DisplayName("A task deleted with no timestamp is left out")
        void deletedWithoutTimestamp_IsExcluded() {
            Task deleted = task(1, maths).deleted(true).build();

            assertTrue(taskIds(build(List.of(maths), List.of(deleted), false)).isEmpty());
        }

        @Test
        @DisplayName("A task completed on an earlier day is left out")
        void completedBeforeDay_IsExcluded() {
            Task done = task(1, maths).completedDate(DAY_BEFORE).build();

            assertTrue(taskIds(build(List.of(maths), List.of(done), false)).isEmpty());
        }

        @Test
        @DisplayName("Tasks of a subject deleted before the day ended are left out")
        void subjectDeletedDuringDay_IsExcluded() {
            Subject gone = Subject.builder().id(3L).name("Gone").deleted(true).deletedAt(DAY_NOON).build();
            Task inGone = task(1, gone).build();

            DaySnapshotPayload payload = build(List.of(gone), List.of(inGone), true);

            assertTrue(payload.subjects().isEmpty());
        }
    }

    @Nested
    @DisplayName("Statuses")
    class StatusTests {

        @Test
        @DisplayName("Completed during the day is COMPLETED, with its date")
        void completedDuringDay_IsCompleted() {
            Task done = task(1, maths).completedDate(DAY_NOON).build();

            SnapshotTask snapshot = only(build(List.of(maths), List.of(done), false));

            assertEquals(TaskStatus.COMPLETED, snapshot.status());
            assertEquals(DAY_NOON, snapshot.completedDate());
        }

        @Test
        @DisplayName("Completed after the day shows as pending, without a completed date")
        void completedAfterDay_IsPending() {
            Task doneLater = task(1, maths).completedDate(DAY_AFTER).build();

            SnapshotTask snapshot = only(build(List.of(maths), List.of(doneLater), false));

            assertEquals(TaskStatus.PENDING, snapshot.status());
            assertNull(snapshot.completedDate());
        }

        @Test
        @DisplayName("Pending with a deadline before the day ended is OVERDUE")
        void pendingWithPassedDeadline_IsOverdue() {
            Task late = task(1, maths).deadline(DAY.atTime(18, 0)).build();

            assertEquals(TaskStatus.OVERDUE, only(build(List.of(maths), List.of(late), false)).status());
        }

        @Test
        @DisplayName("Completed after the day, with a deadline that had passed, is OVERDUE")
        void completedLaterWithPassedDeadline_IsOverdue() {
            Task late = task(1, maths).deadline(DAY_BEFORE).completedDate(DAY_AFTER).build();

            assertEquals(TaskStatus.OVERDUE, only(build(List.of(maths), List.of(late), false)).status());
        }

        @Test
        @DisplayName("Pending with a later deadline or none is PENDING")
        void pendingWithFutureOrNoDeadline_IsPending() {
            Task future = task(1, maths).deadline(NEXT_MIDNIGHT).build();
            Task none = task(2, maths).build();

            DaySnapshotPayload payload = build(List.of(maths), List.of(future, none), false);

            assertTrue(payload.subjects().get(0).tasks().stream()
                    .allMatch(t -> t.status() == TaskStatus.PENDING));
        }

        @Test
        @DisplayName("Copies the task's fields and marks routine tasks")
        void copiesFields() {
            Task routine = task(1, maths)
                    .title("Read")
                    .description("Chapter 2")
                    .priority(Task.Priority.HIGH)
                    .deadline(NEXT_MIDNIGHT)
                    .recurringTask(RecurringTask.builder().id(9L).build())
                    .build();

            SnapshotTask snapshot = only(build(List.of(maths), List.of(routine), false));

            assertEquals("Read", snapshot.title());
            assertEquals("Chapter 2", snapshot.description());
            assertEquals(Task.Priority.HIGH, snapshot.priority());
            assertEquals(NEXT_MIDNIGHT, snapshot.deadline());
            assertTrue(snapshot.recurring());
        }
    }

    @Nested
    @DisplayName("Subjects and summary")
    class SubjectAndSummaryTests {

        @Test
        @DisplayName("Reconstructed: only subjects with tasks that day")
        void reconstructed_OnlySubjectsWithTasks() {
            Task inMaths = task(1, maths).build();

            DaySnapshotPayload payload = build(List.of(maths, history), List.of(inMaths), false);

            assertEquals(List.of("Maths"), payload.subjects().stream().map(SnapshotSubject::name).toList());
        }

        @Test
        @DisplayName("Live: empty subjects are kept, as the dashboard shows them")
        void live_KeepsEmptySubjects() {
            Task inMaths = task(1, maths).build();

            DaySnapshotPayload payload = build(List.of(history, maths), List.of(inMaths), true);

            assertEquals(List.of("Maths", "History"), payload.subjects().stream().map(SnapshotSubject::name).toList());
            assertTrue(payload.subjects().get(1).tasks().isEmpty());
        }

        @Test
        @DisplayName("Summary counts each status and the total")
        void summary_CountsStatuses() {
            List<Task> tasks = List.of(
                    task(1, maths).completedDate(DAY_NOON).build(),
                    task(2, maths).completedDate(DAY_NOON).build(),
                    task(3, history).build(),
                    task(4, history).deadline(DAY_BEFORE).build(),
                    task(5, history).completedDate(DAY_BEFORE).build()
            );

            DaySnapshotPayload.Summary summary = build(List.of(maths, history), tasks, false).summary();

            assertEquals(4, summary.total());
            assertEquals(2, summary.completed());
            assertEquals(1, summary.pending());
            assertEquals(1, summary.overdue());
        }

        @Test
        @DisplayName("A day with no tasks gives an empty snapshot")
        void noTasks_IsEmpty() {
            DaySnapshotPayload payload = build(List.of(maths), List.of(), false);

            assertTrue(payload.subjects().isEmpty());
            assertEquals(0, payload.summary().total());
        }
    }
}
