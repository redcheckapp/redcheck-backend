# Interface preferences in the account

## Context

The web app is getting a new interface. The current one stays as "Legacy", and the new one can be laid out in two ways, "Cuaderno" and "Clásica" (`redcheck-frontend/specs/notebook-dashboard.md`). A user's choice has to follow them to every device, so it lives in the account and not only in the browser.

## Requirements

### Data

- `User` gets two nullable columns, `uiStyle` (`NEW` or `LEGACY`) and `uiLayout` (`NOTEBOOK` or `CLASSIC`), both enums stored as strings.
- Null means the user never chose. The backend does not fill in a default, so the frontend decides what someone who never chose sees and can change it at release without touching any row. Being nullable, `ddl-auto=update` can add both columns to a table with rows.

### Reading

- `GET /users/profile` also returns `uiStyle` and `uiLayout`, null included.

### Writing

- `PATCH /users/me/ui-preferences` takes `{ uiStyle, uiLayout }` and answers 204.
- A missing or null field leaves the stored value as it was, so the frontend can send only what changed.
- An unknown value is a 400 and stores nothing.
- A demo account gets a 403, as with the alias, through `DemoAccountUtils` and `DemoAccountRestrictedException`. Those accounts are shared, and one visitor must not change the interface for the rest.
- The endpoint sits under `/users`, so it already needs a web session, MCP tokens already get a 403, and the frontend's nginx already proxies it.

### Tests

- `UserServiceTest` covers saving both values, saving one without touching the other, and the demo account.
- `UserControllerIntegrationTest` covers the profile with and without a choice, the 204, the 400 for an unknown value and the 403 for a demo account.
- If either class does not exist yet, create it in the style of the other tests.

### Docs

- `CLAUDE.md` gets a short note on both fields, what null means and the demo guard.

## Acceptance criteria

| Id | Check | How |
|---|---|---|
| tests-pass | The whole test suite passes | `./mvnw test` exits 0 |

## Out of scope

- Moving other preferences (theme, language, checkbox style) to the account.
- The frontend, which has its own specs.
