package com.redcheck.backend.service;

import com.redcheck.backend.dto.response.DaySnapshotPayload;
import com.redcheck.backend.dto.response.DaySnapshotPayload.SnapshotSubject;
import com.redcheck.backend.dto.response.DaySnapshotPayload.SnapshotTask;
import com.redcheck.backend.dto.response.DaySnapshotPayload.Summary;
import com.redcheck.backend.dto.response.DaySnapshotPayload.TaskStatus;
import com.redcheck.backend.entity.Subject;
import com.redcheck.backend.entity.Task;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Builds how day D's task list looked when D ended (the dashboard at
// 23:59:59, frozen) from the user's subjects and tasks. The one function
// behind both live snapshots (right after midnight, so the data is still
// exactly as it was) and reconstructed ones (later, an approximation:
// edits, un-completed tasks and purged trash can't be seen).
//
// With S = D 00:00 and E = D+1 00:00, a task is on D's list when:
//   - assignedDate < E          it existed by the end of D (this also keeps
//                               out routine tasks generated at midnight)
//   - not deleted before E      deletedAt null or >= E
//   - completedDate null or >= S  not completed on an earlier day
// Status: COMPLETED if completed in [S, E); else OVERDUE if deadline < E;
// else PENDING. A task completed after D is pending or overdue here.
public final class DaySnapshotBuilder {

    private DaySnapshotBuilder() {
    }

    // includeEmptySubjects: true for live snapshots (the dashboard shows
    // empty subjects too); false for reconstructed ones, since subjects have
    // no creation date to tell whether they existed on D.
    public static DaySnapshotPayload build(LocalDate date, List<Subject> subjects, List<Task> tasks,
                                           boolean includeEmptySubjects) {
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();

        Map<Long, List<SnapshotTask>> tasksBySubjectId = new HashMap<>();
        tasks.stream()
                .sorted(Comparator.comparing(Task::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .filter(task -> isOnListAtEndOfDay(task, start, end))
                .forEach(task -> tasksBySubjectId
                        .computeIfAbsent(task.getSubject().getId(), id -> new ArrayList<>())
                        .add(toSnapshotTask(task, start, end)));

        List<SnapshotSubject> snapshotSubjects = new ArrayList<>();
        int completed = 0;
        int pending = 0;
        int overdue = 0;

        List<Subject> orderedSubjects = subjects.stream()
                .sorted(Comparator.comparing(Subject::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        for (Subject subject : orderedSubjects) {
            if (!existedAtEndOfDay(subject.isDeleted(), subject.getDeletedAt(), end)) {
                continue;
            }
            List<SnapshotTask> subjectTasks = tasksBySubjectId.getOrDefault(subject.getId(), List.of());
            if (subjectTasks.isEmpty() && !includeEmptySubjects) {
                continue;
            }
            for (SnapshotTask task : subjectTasks) {
                switch (task.status()) {
                    case COMPLETED -> completed++;
                    case PENDING -> pending++;
                    case OVERDUE -> overdue++;
                }
            }
            snapshotSubjects.add(new SnapshotSubject(
                    subject.getId(), subject.getName(), subject.isArchived(), List.copyOf(subjectTasks)));
        }

        Summary summary = new Summary(completed + pending + overdue, completed, pending, overdue);
        return new DaySnapshotPayload(summary, List.copyOf(snapshotSubjects));
    }

    static boolean isOnListAtEndOfDay(Task task, LocalDateTime start, LocalDateTime end) {
        if (task.getAssignedDate() == null || !task.getAssignedDate().isBefore(end)) {
            return false;
        }
        if (!existedAtEndOfDay(task.isDeleted(), task.getDeletedAt(), end)) {
            return false;
        }
        return task.getCompletedDate() == null || !task.getCompletedDate().isBefore(start);
    }

    // Deleted with no timestamp can't be placed in time: leave it out.
    static boolean existedAtEndOfDay(boolean deleted, LocalDateTime deletedAt, LocalDateTime end) {
        if (deletedAt != null) {
            return !deletedAt.isBefore(end);
        }
        return !deleted;
    }

    private static SnapshotTask toSnapshotTask(Task task, LocalDateTime start, LocalDateTime end) {
        LocalDateTime completedDate = task.getCompletedDate();
        boolean completedThatDay = completedDate != null && !completedDate.isBefore(start) && completedDate.isBefore(end);

        TaskStatus status;
        if (completedThatDay) {
            status = TaskStatus.COMPLETED;
        } else if (task.getDeadline() != null && task.getDeadline().isBefore(end)) {
            status = TaskStatus.OVERDUE;
        } else {
            status = TaskStatus.PENDING;
        }

        return new SnapshotTask(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getPriority(),
                task.getDeadline(),
                // Completed after D: on D it was still pending, so no date.
                completedThatDay ? completedDate : null,
                task.getRecurringTask() != null,
                status
        );
    }
}
