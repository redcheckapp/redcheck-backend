# API inventory for redcheck-mcp

## Context

We are designing `redcheck-mcp`, an MCP server that lets agents (Claude, ChatGPT, Gemini) use RedCheck through this API. To choose its tools, prompts and resources we need an exact list of the endpoints the backend exposes today. This is a read-only investigation: nothing in this repo changes.

## Requirements

- List every controller under `src/main/java` with each endpoint: HTTP method, path, request/response DTO and a one-line purpose.
- Note which endpoints are user-facing, admin-only (`/admin/**`) or public (`/auth/**`).
- Note how errors surface for each domain (mapped status codes vs. unhandled exceptions).
- Report the result in the conversation. No file in the repo is created or changed.

## Acceptance criteria

| Id | Check | How |
|---|---|---|
| tree-unchanged | The working tree has no changes | `git diff --quiet` exits 0 |

## Out of scope

- Any change to code, config or docs.
- Designing the MCP server itself; that goes in its own spec in `redcheck-mcp`.
