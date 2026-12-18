# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project status

This is the Caramel AI Tech Support Chat Assistant. Both projects exist: `backend/` (Spring Boot 4.0.9, Spring AI 2.0.2, Java 21, Maven) and `frontend/` (Vite, React, strict TypeScript, Vitest).

`prd.md` is the source of truth for scope, functional requirements (FR-1 to FR-7), and open questions. Check it before making product decisions. The feature spec, plan, research notes, contracts and task list are in `specs/001-support-chat-assistant/`.

## Commands

Run from the repo root (`Week4/CHATBOT/`). Needs JDK 21, Maven 3.9 and Node 22.

| Task | Command |
|------|---------|
| Backend build and all mocked tests (no key, no network) | `cd backend && mvn -q verify` |
| Backend tests only | `cd backend && mvn test` |
| Live tests against the real model (needs a valid `GOOGLE_AI_API_KEY`) | `cd backend && mvn test -Plive-eval` |
| One live test | `cd backend && mvn test -Plive-eval -Dtest=LiveEvalTest` |
| Run the backend (port 8080) | `cd backend && mvn spring-boot:run` |
| Run the backend on another port | `cd backend && mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8081` |
| Install frontend dependencies | `cd frontend && npm install` |
| Run the frontend (dev server, proxies `/api`) | `cd frontend && npm run dev` |
| Run the frontend against a backend on another port | `cd frontend && BACKEND_URL=http://localhost:8081 npm run dev` |
| Frontend tests, type-check, lint, build | `cd frontend && npm test && npx tsc -b && npm run lint && npm run build` |
| Secrets check (run before every commit) | `./scripts/check-secrets.sh` (add `--history` to scan git history) |

Notes: the default Maven build excludes tests tagged `live`. The backend writes its log to `backend/target/app.log`. Port 8080 is used by another service on the original development machine, which is why the `8081` variants exist.

## Architecture

- **Frontend:** React + TypeScript chat UI. It sends `POST /api/chat/stream` with `{ "sessionId", "message" }` and renders the reply as it streams in (server-sent events: `token`, then `done` or `error`). `POST /api/chat` returns the whole `{ "reply" }` at once and is kept as the simple first contract. The `sessionId` is a UUID kept in memory only, so a reload or "New chat" starts a new conversation.
- **Backend:** Java + Spring Boot with Spring AI. A `ChatClient` sends requests to `gemma-4-26b-a4b-it` on Google AI Studio, with a system prompt (`backend/src/main/resources/prompts/support-system.st`) that defines the Caramel AI support role and scope. Spring AI chat memory (message window, last N messages per `sessionId`) sits on a bounded, expiring in-memory store (`BoundedChatMemoryRepository`).
- **Model quirks (found with live spikes, see `specs/001-support-chat-assistant/research.md`):** the model returns its reasoning as a separate response part flagged `isThought`. `ChatClient...content()` would return that reasoning, so always build replies with `ModelThoughts.answerText(...)` and never store thought messages. `thinking-level: MINIMAL` is set in `application.yml` because otherwise the reasoning can use up the whole output budget and the answer is empty.

## Constraints that shape the code

- **Secrets:** `GOOGLE_AI_API_KEY` lives in `.env` and is read only by the backend. It must never reach the browser bundle or git. `.env` is already ignored by the repo-root `.gitignore`.
- **Scope:** The assistant answers only LLM inferencing support questions and politely declines everything else (FR-3). Login, account lookup, billing, refunds, voice, and image input are out of scope for v1.
- **Cost control:** History is capped at a fixed number of recent messages to keep requests small.
- **Errors:** If Google AI Studio is unavailable or rate-limited, the backend returns a friendly error instead of failing silently. The UI shows a loading indicator while waiting and a clear message on errors (FR-5).
- **Hand-off:** When the assistant cannot resolve an issue, its reply must tell the user how to reach human support (FR-4). The escalation channel is still undecided, so do not invent a support email or ticket URL.
- **Streaming:** Replies stream to the UI (FR-6). Streaming is a separate endpoint (`/api/chat/stream`, contract in `specs/001-support-chat-assistant/contracts/chat-stream.md`), so the first contract `POST /api/chat` is unchanged.

## Open questions

These are listed in `prd.md` §12 and are not decided. Ask the user before hard-coding any of them: the v1 support topics, the escalation path, the tone and brand voice, and the Google AI Studio rate limits and quotas for `gemma-4-26b-a4b-it`. In the code they are configuration only: `caramel.support.contact` (a marked placeholder until chosen), `caramel.assistant.topics`, `caramel.assistant.tone` and `caramel.assistant.facts-file` in `backend/src/main/resources/application.yml`.

## Secrets in `.mcp.json`

`.mcp.json` contains a plaintext GitHub token in its `Authorization` header. Never copy that value into code, docs, commits, or chat output.
