# MCP tokens

## Context

`redcheck-mcp` lets agents (Claude, ChatGPT, Gemini) use RedCheck through this API. In sprint 2 it becomes an OAuth authorization server: the user signs in on its login page, and the client gets a token that works against this API. That token must not be the web app's 24-hour JWT. It has to last longer, be revocable one by one, and only open what an agent needs.

This spec adds that token to the backend. The MCP server gets one with the user's JWT right after login and hands it to the client as its OAuth access token. Every MCP tool call then reaches this API with `Authorization: Bearer rcm_...`.

The demo accounts are shared by everyone who tries the app. Through MCP they are read-only, so one agent can't wreck the demo data for everybody else. The web app's demo stays as it is.

## Requirements

### Token

- Format: `rcm_` followed by 32 random bytes (`SecureRandom`) in base64url without padding. The prefix tells it apart from a JWT.
- Only the SHA-256 hash (hex) is stored, with a unique index. The plain token is returned once, on creation, and never again.
- New entity `McpToken`: `id`, `user` (`@OnDelete(CASCADE)`, no collection on `User`), `name` (the client's name, 1 to 100 chars), `tokenHash`, `createdAt`, `lastUsedAt` (nullable), `expiresAt`, `revokedAt` (nullable).
- Lifetime: 90 days. For a demo account, 24 hours.
- A token is valid when it exists, `revokedAt` is null and `expiresAt` is in the future.
- `lastUsedAt` is written at most once an hour per token, with a targeted UPDATE, the same way `User.lastSeenAt` is. A failed write is logged, never thrown.
- A scheduled job deletes tokens that expired or were revoked more than 7 days ago, daily, like `PasswordResetTokenCleanupSchedulerService`.

### Endpoints

All under `/mcp-tokens`. Only the web JWT reaches them, except `GET` and `DELETE /mcp-tokens/current`. A request made with an MCP token gets 403 on every other path here.

- `POST /mcp-tokens` with `{name}` returns 201 with `{id, name, token, createdAt, expiresAt}`. `name` is validated with `@Valid` (400 with `fieldErrors`). This works for demo accounts too: they need a token to try the MCP.
- `GET /mcp-tokens` lists the caller's valid tokens, most recent first: `{id, name, createdAt, lastUsedAt, expiresAt}`. Never the token or its hash.
- `DELETE /mcp-tokens/{id}` revokes it (`revokedAt = now`) and returns 204. Revoking an already revoked token is also 204. A missing or not-owned id is a 404 through `ResourceNotFoundException` (`McpTokenNotFoundException`, `McpTokenNotOwnedException`).
- `GET /mcp-tokens/current` takes only an MCP token and returns `{id, name, username, demo, expiresAt}`. The MCP server uses it to check a token and to know whether the account is a demo one. Called with a web JWT it is 403.
- `DELETE /mcp-tokens/current` takes only an MCP token and revokes that same token (204). The MCP server calls it when a client revokes its token through OAuth. A token revoking itself does no harm, so a demo account may do it too.

### Authentication

- `JwtAuthenticationFilter` treats a bearer that starts with `rcm_` as an MCP token: it hashes it, looks it up, and if valid authenticates its user with an extra authority, `MCP_TOKEN`. An invalid, revoked or expired MCP token leaves the request unauthenticated, the same as an invalid JWT. The lookup lives in `McpTokenService`. The filter gets it through an interface or event so the `@WebMvcTest` slices don't need a new constructor dependency (see the note on `UserActivityService` in `CLAUDE.md`).
- Requests with the `MCP_TOKEN` authority get 403 on `/users/**`, `/admin/**`, `/auth/**` (not filtered today, but say so explicitly) and `/mcp-tokens/**` except `GET` and `DELETE /mcp-tokens/current`. A leaked MCP token can't change the password, delete the account or mint more tokens.
- An MCP token of a demo account (`DemoAccountUtils#isDemoAccount`) gets 403 on any method other than `GET` and `HEAD` (except `DELETE /mcp-tokens/current`), as a `ProblemDetail` with detail `Demo accounts are read-only through MCP`. A web JWT of a demo account behaves as today.
- These rules live in `SecurityConfig` (or one filter right after authentication), not in each controller.

### Tests

- `McpTokenServiceTest`: creation (format, only the hash is stored, 90 days vs 24 h for demo), validation (unknown, revoked, expired), revoke (owner, idempotent, not owned → 404), throttled `lastUsedAt`, cleanup.
- `McpTokenControllerIntegrationTest`: the four endpoints, their status codes and that no response carries the token except creation.
- A test that `@Import`s the real `SecurityConfig` (like `AdminControllerIntegrationTest`) for the rules: an MCP token gets 403 on `/users/profile`, `/admin/...` and `POST /mcp-tokens`; a demo MCP token gets 403 on a `POST` and 200 on a `GET`; a demo web JWT can still `POST`.
- The filter: `rcm_` bearer → MCP auth with `MCP_TOKEN`; invalid one → unauthenticated; a JWT behaves as before.
- `CLAUDE.md` gets a short section on MCP tokens.

## Acceptance criteria

| Id | Check | How |
|---|---|---|
| tests-pass | The whole test suite passes | `./mvnw -q test` exits 0 |
| token-tests | The MCP token tests exist and pass | `./mvnw -q test -Dtest='McpToken*Test'` exits 0 |

## Out of scope

- The OAuth flow, login page and consent: they live in `redcheck-mcp` (`specs/oauth.md`).
- The "Connected apps" screen in `redcheck-frontend` (its own spec).
- Scopes per token (read vs. write): every non-demo token has the same access for now.
- Refresh tokens: when a token expires, the client signs in again.
- Deployment changes.
