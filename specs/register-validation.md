# Registration validation

## Context

`POST /auth/register` accepts anything: `RegisterRequestDTO` has no constraints and `AuthController#register` has no `@Valid`. A one-character password, a blank username or an email with no `@` all create an account (the browser's `type="email"` is the only check, and only in the web app). Resetting a password already requires 8 characters (`PasswordResetService.NEW_PASSWORD_MIN_LENGTH`), so registration is the weak point.

`GlobalExceptionHandler` already turns `@Valid` failures into a 400 `ProblemDetail` with `fieldErrors: [{field, message}]`, so the frontend can show each one under its field (a follow-up frontend spec).

## Requirements

### Rules

`RegisterRequestDTO` gets Bean Validation constraints, and `AuthController#register` takes it with `@Valid`:

- `username`: not blank, 3 to 30 characters, only letters, digits, `.`, `_` and `-` (`^[A-Za-z0-9._-]+$`). No `@`: login accepts an email or a username in the same field, so a username must never look like an email.
- `email`: not blank, a valid email (`@Email`), at most 254 characters.
- `password`: not blank, 8 to 72 characters. 72 is BCrypt's limit: longer passwords would be silently cut.

Each constraint has a short English `message` (e.g. `"Password must be at least 8 characters long"`). The frontend shows its own translated text per field, so these are for API callers and logs.

### Order and behavior

- Validation runs before `AuthService#register`, so an invalid request never reaches the "already registered" checks: an invalid *and* taken email gets 400, not 409.
- `AuthService#register` repeats the password length check (8 to 72), as `NoteService` does for notes, so a caller that skips `@Valid` (a test, a future endpoint) still can't store a short password. One shared constant for the 8 with `PasswordResetService`.
- Nothing changes for existing accounts, login, Google sign-in (its generated usernames are lowercase letters and digits, already valid) or the demo accounts.

### Docs

- `CLAUDE.md`: the rules, why 72 and why no `@` in usernames.

### Tests

- Controller test for `/auth/register` with the real `GlobalExceptionHandler`:
  - a valid request still returns 200 with a token;
  - a short password, a blank username, a username with `@` or a space, a 31-character username, an invalid email and a 73-character password each return 400 with a `fieldErrors` entry for that field;
  - several invalid fields at once return one entry per field;
  - an invalid but taken email returns 400 (validation first).
- `AuthServiceTest`: a password under 8 characters is refused even without `@Valid`.

## Acceptance criteria

| Id | Check | How |
|---|---|---|
| tests-pass | The whole test suite passes | `./mvnw test` exits 0 |

## Out of scope

- The frontend showing `fieldErrors` (its own spec in `redcheck-frontend`).
- Password strength beyond length, email normalization (case, spaces), and changing existing usernames.
- `ChangePasswordRequestDTO` and the reset-password endpoint.
