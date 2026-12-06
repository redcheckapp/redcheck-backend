# Spec: day snapshots (read-only history of past days)

## Context

Users want to look back at past days like flipping back pages in a paper planner: how their task list looked when each day ended, with the tasks they completed ticked, the ones left pending, and the ones that were overdue. A past day is a final photo. Nothing in it can ever change, whatever happens to the live tasks afterwards.

Reconstructing a past day from the live `Task` rows is not a photo: titles, deadlines and subjects get edited, un-completing a task clears its `completedDate`, and the trash purge hard-deletes tasks. So each day is captured once, stored as an immutable copy, and only read afterwards.

- **Live snapshot:** taken by a nightly job right after the day ends. This is the normal case from deployment on.
- **Reconstructed snapshot:** built from current data for days before deployment (one-time backfill) and for any day the nightly job missed. It is stored exactly like a live one and is just as immutable, but it is marked `RECONSTRUCTED` so the user knows it is an approximation.

Production has no timezone configured: the JVM runs in UTC, so "today", "end of day" and every `@Scheduled` cron are UTC today. RedCheck's users are in Spain, so the backend moves to `Europe/Madrid`. This also moves the existing schedulers (routines, progress records, trash purge) to Madrid midnight, which is what they were meant to do. Timestamps already stored (`assignedDate`, `completedDate`, `deletedAt`) were written as UTC wall-clock time and are not converted; the only visible effect is that reconstructed days can be off by one to two hours around midnight, which is acceptable because they are marked as reconstructed. Deadlines come from the browser as local time, so the overdue check becomes correct with this change.

The frontend side is `redcheck-frontend/specs/day-history-view.md`.

## Requirements

### Timezone

1. The backend's default timezone is `Europe/Madrid`, set in one place (`AppTimeZone`, applied first thing in `RedCheckApiApplication.main`, before Spring starts), so every `LocalDateTime.now()`, `LocalDate.now()` and `@Scheduled` cron uses it in every environment, without depending on Docker or compose settings.

### What a snapshot contains

2. A snapshot of day D shows the dashboard exactly as `GET /subjects/with-tasks` would have returned it at 23:59:59 of D, frozen. Each task carries a status:
   - `COMPLETED`: completed during D.
   - `OVERDUE`: still pending at the end of D, with a deadline before the end of D.
   - `PENDING`: any other task still pending at the end of D.
3. Everything shown is copied into the snapshot, never referenced: per subject, its id, name and `archived` flag; per task, its id, title, description, priority, deadline, completedDate, whether it came from a routine, and its status. Renaming, editing, completing, deleting or purging anything later never changes a stored snapshot.
4. The snapshot also stores a summary: total, completed, pending and overdue counts.
5. **Live snapshots** reuse the dashboard's own logic (`SubjectService#getAllSubjectsWithTasks`), so they include the same subjects the dashboard shows, empty ones included.
6. **Reconstructed snapshots** for day D, with S = D at 00:00 and E = D+1 at 00:00, include every task of the user, deleted ones included, where:
   - `assignedDate < E` (it existed by the end of D; this also keeps out routine tasks generated at midnight),
   - `deletedAt` is null or `>= E` (it had not been deleted yet),
   - `completedDate` is null or `>= S` (it had not been completed on an earlier day).

   Status: `COMPLETED` if `completedDate` is in [S, E); otherwise `OVERDUE` if `deadline < E`, else `PENDING`. A task completed after D shows as pending or overdue, as it was at the end of D. Only subjects with at least one task in the snapshot appear (subjects have no creation date to reconstruct from), using the subject's current name.
7. One function builds both kinds from a user and a date (`DaySnapshotBuilder`); live and reconstructed differ only in the data source and the `source` field.

### Storage and immutability

8. New entity `DaySnapshot`: `user`, `snapshotDate` (`LocalDate`), `source` (`LIVE` or `RECONSTRUCTED`), `capturedAt`, `schemaVersion` (1), and `payload` (the JSON above, serialized with the app's Jackson mapper, `LONGTEXT`). Unique on (`user`, `snapshotDate`).
9. Immutable by construction, not by convention:
   - the entity is Hibernate `@Immutable` and every column is `updatable = false`;
   - its repository extends Spring Data's plain `Repository`, not `JpaRepository`, and only declares lookup and insert methods: no delete, no update, no bulk query;
   - no service method changes or deletes a snapshot;
   - creating a snapshot for a (user, date) that already has one does nothing; it never overwrites, live or reconstructed.
10. The only way snapshots disappear is deleting the user's account: `DaySnapshot.user` uses `@OnDelete(action = OnDeleteAction.CASCADE)` (same as `PasswordResetToken.user`), with no collection on `User`.

### Jobs

11. **Nightly capture:** `DaySnapshotSchedulerService` runs at 00:00:30 `Europe/Madrid` (after the routine generator) and stores yesterday's snapshot as `LIVE` for every user that has at least one task, deleted ones included. Each user is processed in its own try/catch, so one failure is logged and skipped, never aborting the rest (same pattern as `RecurringTaskSchedulerService`).
12. **Catch-up and backfill:** on application startup and after each nightly run, for every user, every date from the day of their first task (`min(assignedDate)`) up to yesterday that has no snapshot gets a `RECONSTRUCTED` one. On the first deployment this is the backfill of the whole history. It loads each user's tasks and subjects once, not once per day, and runs asynchronously, so it never delays startup.
13. Days with no tasks in that range get an empty snapshot too, so the frontend can go day by day without gaps. Users with no tasks at all get none.

### API (read only)

14. `GET /tasks/history` returns `{ firstDate, lastDate }` for the current user, the oldest and newest snapshot dates, both null when there are none.
15. `GET /tasks/history/{date}` (ISO date) returns the current user's snapshot for that date: `date`, `source`, `capturedAt`, `summary` and `subjects` with their tasks as stored. `404` if there is none (another user's snapshot is never reachable: the lookup is by date and the current user). `400` for a malformed date.
16. No other HTTP method exists on these paths: `POST`, `PUT`, `PATCH` and `DELETE` get `405`.
17. These paths sit under `/tasks`, which the frontend's `nginx.conf` already proxies, so no nginx change is needed.

### Docs

18. `CLAUDE.md` gets a short "Day snapshots" note: why snapshots are stored copies, live vs reconstructed, the immutability rules, and the timezone change.

## Acceptance criteria

| Id | Check | How |
|---|---|---|
| timezone | `AppTimeZone` sets the JVM default to Europe/Madrid | `./mvnw test -Dtest=AppTimeZoneTest` exits 0 |
| builder-rules | Reconstruction rules: inclusion by assignedDate, deletedAt and completedDate; the three statuses; midnight routine tasks excluded; task completed after D shows pending; only subjects with tasks; summary counts | `./mvnw test -Dtest=DaySnapshotBuilderTest` exits 0 |
| service-rules | Nightly capture stores LIVE for yesterday; catch-up fills every missing day from the first task date as RECONSTRUCTED, empty days included; an existing snapshot is never overwritten; one failing user doesn't stop the others; users without tasks are skipped | `./mvnw test -Dtest=DaySnapshotServiceTest` exits 0 |
| api-read-only | GET bounds; GET a date returns the stored snapshot; 404 when missing; 400 for a malformed date; POST, PUT, PATCH and DELETE get 405 | `./mvnw test -Dtest=DaySnapshotControllerIntegrationTest` exits 0 |
| tests-pass | The whole suite passes | `./mvnw test` exits 0 |

## Out of scope

- Any way to edit, delete or regenerate a snapshot, for users or admins.
- Per-user timezones. Everyone uses `Europe/Madrid`.
- Converting timestamps already stored in UTC.
- Changes to the calendar endpoint (`GET /tasks?from=&to=`) or to how past days work in the calendar.
- Retention limits: snapshots are kept until the account is deleted.
- Notes, calendar events and routines stats in the snapshot: only the task list.
- The frontend (see `redcheck-frontend/specs/day-history-view.md`).
