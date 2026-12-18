# Implementation Plan: Caramel AI Support Chat Assistant

**Branch**: `001-support-chat-assistant` (spec directory name; the repo is still on `main`, no feature branch was created) | **Date**: 2026-11-14 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/001-support-chat-assistant/spec.md`, constrained by `.specify/memory/constitution.md` (v1.0.0) and `prd.md` (Draft v0.1).

## Summary

Build a web support chat for Caramel AI customers. A React + TypeScript page sends each message to a Spring Boot backend, which asks `gemma-4-26b-a4b-it` on Google AI Studio for a reply through Spring AI. The backend holds a bounded, per-session message window, enforces the support scope and hand-off rules in a server-side system prompt, and turns every provider failure into a friendly error.

Technical approach, from [research.md](./research.md):

- **Backend**: Java 21, Spring Boot 4.0.x, Spring AI 2.0.2 with the Google GenAI starter. A `ChatClient` with `MessageChatMemoryAdvisor` over `MessageWindowChatMemory`. The window is stored in a small bounded, expiring repository so idle sessions cannot grow memory without limit.
- **First contract**: `POST /api/chat` with `{sessionId, message}` returning `{reply}`. Errors use `application/problem+json` with a friendly `detail` and a stable `code`. See [contracts/chat-api.openapi.yaml](./contracts/chat-api.openapi.yaml).
- **Frontend**: Vite + React + strict TypeScript. The `sessionId` is generated in memory per page load, so a reload starts a new conversation, matching the spec.
- **Hardening (milestone 4)**: streaming is a separate endpoint ([contracts/chat-stream.md](./contracts/chat-stream.md)) and new chat is a client-side `sessionId` reset. Neither changes the first contract.
- **Open product questions stay open.** The escalation route, support topics and tone are configuration with no invented defaults. See Constitution Check, Principle III, and "Items that need the owner" below.

## Technical Context

**Language/Version**: Backend Java 21 (JDK 21.0.12 installed). Frontend TypeScript (strict) on Node 22 (v22.22.2 installed).

**Primary Dependencies**:

- Backend: Spring Boot 4.0.9 (Spring AI 2.0.x supports 4.0.x and 4.1.x), Spring AI BOM 2.0.2 (stable on Maven Central; 2.1.0 is only a release candidate), `spring-ai-starter-model-google-genai`, `spring-boot-starter-web`, `spring-boot-starter-validation`. The bounded session store is a small hand-written LRU map (no Caffeine; see Implementation deviations).
- Frontend: React, Vite, Vitest, React Testing Library. Versions are resolved at scaffold time and pinned by the lockfile.

**Storage**: In-memory only. A bounded, expiring map of `sessionId` to the recent messages. Nothing is written to disk and nothing survives a restart (spec FR-003, PRD §4).

**Testing**:

- Backend: JUnit 5 with a mocked `ChatModel` for unit and web-layer tests. The default build never calls the real provider.
- A separate opt-in `live-eval` Maven profile runs the agreed inferencing question set against the real model, for scope decline (FR-004) and hand-off (FR-007).
- Frontend: Vitest + React Testing Library with a mocked `fetch`.
- A secrets-check script gates every change (Constitution, Quality Gates).

**Target Platform**: Linux server for the backend; evergreen desktop browsers for the UI. Local development uses a Vite dev proxy for `/api`, so v1 needs no CORS configuration. Production hosting is not decided and is out of scope for this plan.

**Project Type**: Web application (separate `backend/` and `frontend/` projects).

**Performance Goals**: None set. PRD §6 and the constitution defer response-time targets to testing, and they must be recorded in the spec when decided. This plan only adds request-duration logging so the numbers can be measured.

**Constraints**:

- Request size is bounded by a message cap of 4,000 characters (the spec left this to planning; configurable), a message window of 20 messages (configurable), and a reply cap of 1,024 output tokens (configurable).
- One backend instance. The in-memory window is not shared between instances, so horizontal scaling is out of scope.
- Provider quota is unknown (see Open Questions in the spec and research R14). The design treats HTTP 429 as an expected path.

**Scale/Scope**: Low volume, early product. Session store capped at 1,000 live sessions with a 30-minute idle expiry (configurable). A handful of screens' worth of UI: one chat page.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-checked after Phase 1 design; results below.*

| Principle / rule | Gate | Status |
|------------------|------|--------|
| I. Secrets Stay Server-Side | `GOOGLE_AI_API_KEY` is read from `.env` by the backend only. It is never in the bundle, API responses, logs or git. | **Pass.** Key is bound through `spring.ai.google.genai.api-key=${GOOGLE_AI_API_KEY}` with no default, so startup fails fast if it is missing. No frontend code reads it. `.env` is ignored by the git-root `.gitignore` (verified with `git check-ignore`), and `.env` and `.mcp.json` have never been committed (verified in git history). A `scripts/check-secrets.sh` gate scans source, the built bundle and logs. Actuator `env`/`configprops` endpoints stay off (see risk below). |
| II. Scoped Assistant | Scope and role live in the backend system prompt. Out-of-scope items are not added. | **Pass.** The system prompt is a server-side resource. The client sends only `{sessionId, message}`. No login, account lookup, billing, voice, image or cross-session history appears anywhere in the design. |
| III. Honest Hand-Off | No invented contact details. Configurable, clearly marked placeholder until the route is chosen. Do not fabricate Caramel facts. | **Pass.** `caramel.support.contact` defaults to a marked placeholder (`[SUPPORT CONTACT NOT YET CONFIGURED]`). The prompt must quote it verbatim in every hand-off, so tests can assert on it. v1 has no Caramel knowledge base (PRD §4), so the prompt requires a hand-off for Caramel-specific facts. An optional owner-supplied facts file is the only way to add facts. |
| IV. Resilient and Transparent Failures | Friendly errors; no stack traces, provider payloads or keys; loading indicator; a test per failure path. | **Pass.** A single `@RestControllerAdvice` maps provider failures to `problem+json` with fixed friendly text. The UI shows a loading state and the error `detail`. A test is planned for each of: rate limit, unavailable, timeout, empty reply, invalid request, unexpected error. |
| V. Cost-Bounded, Simple by Default | Fixed, configurable message window per `sessionId`. Contract is `POST /api/chat` `{sessionId,message}` returning `{reply}`. Streaming and new chat must not complicate the first contract. | **Pass, with two justified additions** (see Complexity Tracking). The first contract is unchanged. Streaming is a separate endpoint added in milestone 4. New chat needs no backend change. |
| Tech & Product Constraints | React + TS; Java + Spring Boot + Spring AI `ChatClient`; model `gemma-4-26b-a4b-it` on Google AI Studio; nothing persists across sessions. | **Pass.** No change of model or provider. |
| Quality Gates | Milestone order; PRD traceability; secrets check; automated tests for P0; open questions answered by the user before being hard-coded. | **Pass.** Milestones follow PRD §11. The three unanswered product questions are not hard-coded (see below). |
| Governance | Undecided items MUST NOT be assumed. | **Pass, with a flag.** The spec still has three `[NEEDS CLARIFICATION]` markers (escalation route, support topics, tone). The plan makes each one configuration and hard-codes none of them. They must be answered before release. |

**Re-check after Phase 1 design**: unchanged, all gates pass. The one new risk found in design (the shared `.env` also holds a GitHub token that would be loaded into the Spring environment) is mitigated by keeping actuator off and adding a test for it. See research R10.

## Items that need the owner

These do not block `/speckit-tasks`, but each blocks a release or a specific task, and none is assumed in code.

| # | Item | Where it bites | Plan's handling |
|---|------|----------------|-----------------|
| 1 | Human-support route (spec FR-009, PRD §12 Q2) | Hand-off replies show a placeholder until set | `caramel.support.contact`, placeholder default |
| 2 | v1 support topics (PRD §12 Q1) | Quality of in-scope answers; test set | `caramel.assistant.topics`, blank by default, so the prompt says only "LLM inferencing support for Caramel AI" |
| 3 | Tone and brand voice (PRD §12 Q3) | Reply style | `caramel.assistant.tone`, blank by default, so the prompt carries no tone instruction |
| 4 | Provider quota (PRD §12 Q4) | Capacity planning | Must be read from the owner's AI Studio rate-limit page; Google no longer publishes per-model figures (research R14) |
| 5 | `GOOGLE_AI_API_KEY` is not yet in `.env` | Live spike, live eval and manual validation | Code and mocked tests do not need it. Add the line to `.env` before the backend spike (see [quickstart.md](./quickstart.md)) |
| 6 | Caramel-specific facts (not in the PRD) | Accuracy goal (PRD §3) | Without a source, the assistant can answer general inferencing questions but must hand off Caramel-specific details. Supply a facts file if more is wanted |
| 7 | Data handling on the provider's free tier | Customer chat content is sent to Google | Unverified claim that Gemma 4 on AI Studio is free-tier only. Confirm Google's terms on data use before real customers use it (research R14) |

## Project Structure

### Documentation (this feature)

```text
specs/001-support-chat-assistant/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output (/speckit-plan command)
├── data-model.md        # Phase 1 output (/speckit-plan command)
├── quickstart.md        # Phase 1 output (/speckit-plan command)
├── contracts/           # Phase 1 output (/speckit-plan command)
│   ├── chat-api.openapi.yaml   # POST /api/chat (first contract)
│   └── chat-stream.md          # POST /api/chat/stream (milestone 4)
├── checklists/
│   └── requirements.md  # Spec quality checklist
└── tasks.md             # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

The repository root for this project is `Week4/CHATBOT/` (the git root is its parent directory).

```text
backend/
├── pom.xml
├── src/
│   ├── main/
│   │   ├── java/ai/caramel/support/
│   │   │   ├── SupportChatApplication.java
│   │   │   ├── chat/
│   │   │   │   ├── ChatController.java          # POST /api/chat
│   │   │   │   ├── ChatService.java             # ChatClient call, empty-reply check
│   │   │   │   ├── ChatRequest.java             # record, Bean Validation
│   │   │   │   └── ChatReply.java               # record
│   │   │   ├── memory/
│   │   │   │   └── BoundedChatMemoryRepository.java   # LRU map, TTL + max sessions
│   │   │   ├── config/
│   │   │   │   ├── ChatProperties.java          # @ConfigurationProperties("caramel")
│   │   │   │   └── ChatClientConfig.java        # ChatClient + memory advisor + system prompt
│   │   │   └── error/
│   │   │       ├── ChatFailure.java             # enum: code, status, friendly text
│   │   │       └── ChatExceptionHandler.java    # @RestControllerAdvice -> ProblemDetail
│   │   └── resources/
│   │       ├── application.yml
│   │       └── prompts/support-system.st        # system prompt template
│   └── test/
│       ├── java/ai/caramel/support/             # unit + web-layer tests (mocked ChatModel)
│       └── resources/eval/questions.yaml        # agreed question set (live-eval profile)
frontend/
├── package.json
├── vite.config.ts                               # dev proxy: /api -> http://localhost:8080
├── index.html
├── src/
│   ├── main.tsx
│   ├── App.tsx
│   ├── api/chatApi.ts                           # fetch wrapper, problem+json parsing
│   ├── hooks/useChat.ts                         # conversation state machine
│   ├── components/
│   │   ├── ChatWindow.tsx
│   │   ├── MessageList.tsx
│   │   └── MessageInput.tsx
│   └── types.ts
└── tests/                                       # Vitest + React Testing Library
scripts/
└── check-secrets.sh                             # secrets gate (source, bundle, logs, git)
.env.example                                     # GOOGLE_AI_API_KEY= (no value; committed)
```

**Structure Decision**: Web application layout with a separate `backend/` and `frontend/`, because the PRD and constitution define two projects that progress independently behind the `/api/chat` contract. The package root is `ai.caramel.support` (an assumption; rename freely before scaffolding). The backend keeps one small package per concern (chat, memory, config, error) with no repository or service layers beyond what is listed.

## Complexity Tracking

> Constitution Check passes. These two additions need justification under Principle V ("added complexity MUST be justified in the plan").

| Addition | Why Needed | Simpler Alternative Rejected Because |
|----------|------------|--------------------------------------|
| `BoundedChatMemoryRepository` (access-ordered LRU map, idle expiry and max sessions) instead of the default `InMemoryChatMemoryRepository` | The window caps messages per session, but the default repository never drops sessions, so memory grows without limit and abandoned conversations linger. Spec FR-003 says nothing is saved for later sessions, and Principle V requires bounded cost. | The default repository is a plain `ConcurrentHashMap` with no expiry or size bound. A hand-rolled `@Scheduled` sweeper is more code than an access-ordered map that purges expired entries on access. |
| Opt-in `live-eval` test profile against the real model | The constitution requires FR-003 and FR-004 behavior to be covered by the agreed question set. Prompt wording cannot be verified with a mocked model. | Mocked-only tests would pass whatever the prompt says. Running the real model in the default build would break "do not call the real provider in CI", spend quota, and make builds flaky. |

## Implementation deviations (2026-11-14)

Found while building and testing against the real model. Details and evidence are in [research.md](./research.md) ("Spike results").

| Area | Plan said | What was built, and why |
|------|-----------|-------------------------|
| Session store | Caffeine cache with `expireAfterAccess` and `maximumSize` | A small access-ordered `LinkedHashMap` (`BoundedChatMemoryRepository`). Caffeine's size eviction uses an admission policy that can reject a brand-new entry in favour of older popular ones, so a new customer's conversation could be dropped the moment the store fills. The map gives exact "least recently used first" behaviour with less code, and the Caffeine dependency was removed. |
| Reply text | `ChatClient...content()` | `ModelThoughts.answerText(chatResponse)`. This model returns its reasoning as a separate response part flagged `isThought`; `content()` returns that first part. Thought parts are also never stored in memory. |
| Model settings | `max-output-tokens: 1024`, no thinking setting | `thinking-level: MINIMAL` and `max-output-tokens: 2048`. Without it the reasoning could use the whole budget (`finish=MAX_TOKENS`, no answer) and replies took 20+ seconds. |
| Request timeout | Not specified | `caramel.chat.request-timeout` (30s, a placeholder to confirm). Spring AI has no property for it, so the service enforces it itself. |
| Error text | "Please type a question (up to 4000 characters)" | The text no longer names a number, because the limit is configurable. |
| Streaming | Separate endpoint, milestone 4 | Built as specified. `/api/chat/stream` is what the UI uses; `/api/chat` stays as the first contract. |
| Frontend message limit | `maxLength` attribute on the input | No `maxLength`: it silently truncates pasted text. The UI shows a counter and blocks sending with a visible message instead. |
| Dev proxy | `/api` to `http://localhost:8080` | Target read from `BACKEND_URL`, default `http://localhost:8080`, because 8080 can be taken. |

Files added beyond the structure tree above: `SupportPromptProvider`, `ModelThoughts`, `MessageLength` and `MessageLengthValidator`, `EmptyReplyException`, `ChatTimeoutException`, `ChatFailureClassifier`, `ChatStreamController` (backend); `src/api/sse.ts`, `src/config.ts`, `tests/helpers.ts`, `tests/setup.ts` (frontend). New configuration keys: `caramel.chat.request-timeout` and, for the live evaluation only, `caramel.eval.min-pass-rate` and `caramel.eval.delay-ms`.
