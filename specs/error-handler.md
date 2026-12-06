# Global error handler

## Context

The API has no `@ControllerAdvice`, `@ExceptionHandler` or `@ResponseStatus`. Every custom exception (`TaskNotFoundException`, `SubjectNotOwnedException`, `SubjectAlreadyExistsException`...) and every `IllegalArgumentException`/`IllegalStateException` thrown by services reaches the client as a generic 500. Only `UserController`, `AuthController`, `AdminController` and `NotificationController` catch their own exceptions.

This blocks `redcheck-mcp`: an agent can't tell "not found" from "wrong input" from "server down", so it can't recover or explain the failure to the user. The frontend gets the same benefit.

## Requirements

- Add one `@RestControllerAdvice` that maps exceptions to `ProblemDetail` (RFC 9457) responses with `type`, `title`, `status` and `detail`.
- Mapping:
  - every `*NotFoundException` -> 404
  - every `*NotOwnedException` -> 404, with the same body as not found, so a caller can't learn that another user's resource exists
  - `SubjectAlreadyExistsException` -> 409
  - `DemoAccountRestrictedException` -> 403
  - `IllegalArgumentException` -> 400
  - `IllegalStateException` -> 409
  - `MethodArgumentNotValidException` (`@Valid`) -> 400, with a `fieldErrors` list of `{field, message}`
- Registration's duplicate email/username: replace the plain `RuntimeException` in `AuthService#register` with a dedicated exception mapped to 409.
- Exceptions already caught in `UserController`, `AuthController`, `AdminController` and `NotificationController` keep their current status codes and bodies.
- Anything not listed still returns 500, and its body must not leak the exception message or stack trace.
- Tests follow the repo's style: `@WebMvcTest` with mocked services, one test per mapping above, in `GlobalExceptionHandlerTest`.
- Update `CLAUDE.md`: replace the note that says there is no global exception handler with how the new one works.

## Acceptance criteria

| Id | Check | How |
|---|---|---|
| handler-tests | Every mapping has a passing test | `./mvnw test -Dtest=GlobalExceptionHandlerTest` exits 0 |
| suite-passes | The whole suite still passes | `./mvnw test` exits 0 |

## Out of scope

- Frontend changes. Before merging, check `redcheck-frontend` for code that relies on the old 500s or reads error text (registration with a duplicate email is the likely case); any fix goes in its own spec there.
- Changing the response shape of the controllers that already catch their own exceptions.
- Localizing error messages.
