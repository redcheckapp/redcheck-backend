# Spec: notes API

## Context

A user suggested a place to write free notes in the app, "so it feels even more like a planner". Their example: "this weekend's priorities are Algebra III and Stochastics". Nothing in RedCheck holds free text today: tasks have deadlines and subjects, events have dates.

This spec adds the backend half: a per-user list of notes with plain CRUD. The frontend half (a Notes modal opened from the Performance panel) is a separate spec in `redcheck-frontend/specs/notes-panel.md` and ships after this one.

## Requirements

- New entity `Note`: `id`, `user` (many-to-one, required), `content` (required, 1 to 5000 characters, stored as `TEXT`), `createdAt`, `updatedAt`. No subject, no date, no soft delete.
- `User` owns its notes with cascade and `orphanRemoval`, like its other collections, so deleting an account deletes its notes.
- Endpoints, all authenticated, all scoped to `currentUser`:
  - `GET /notes`: the caller's notes, most recently updated first.
  - `POST /notes` with `{ "content": "..." }`: creates one, returns it (201).
  - `PUT /notes/{id}` with `{ "content": "..." }`: replaces the content, bumps `updatedAt`, returns it.
  - `DELETE /notes/{id}`: hard delete (204).
- Response DTO: `id`, `content`, `createdAt`, `updatedAt`. Entities never go on the wire.
- Validation: blank content or content over 5000 characters is rejected with 400 before touching the database.
- A note that does not exist, or belongs to another user, is rejected the same way the calendar-event endpoints reject those cases. One user can never read, change or delete another user's note.
- Follow the calendar-event domain (`CalendarEvent` entity, controller, service, repository, DTOs) as the template for layering, naming and `@CrossOrigin`.
- Schema changes go through Hibernate `ddl-auto=update` as usual (see CLAUDE.md). The table is new, so no `columnDefinition` defaults are needed.
- `NoteServiceTest` covers: list returns only the caller's notes in `updatedAt` order; create; update; delete; update and delete of another user's note are refused; blank and too-long content are refused.
- Add a short "Notes" paragraph to CLAUDE.md describing the endpoints and the ownership rule.

## Acceptance criteria

| Id | Check | How |
|---|---|---|
| note-service-tests | The notes service tests pass | `./mvnw test -Dtest=NoteServiceTest` exits 0 |
| full-suite | The whole backend suite still passes | `./mvnw test` exits 0 |

## Out of scope

- The frontend (separate spec).
- `nginx.conf` for `/notes`: it lives in `redcheck-frontend`.
- Trash/restore for notes, pinning, tags, search, linking a note to a date or subject, sharing.
- Seeding notes into the demo accounts.
