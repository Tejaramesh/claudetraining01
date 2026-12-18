# Research: Caramel AI Support Chat Assistant

**Feature**: [spec.md](./spec.md) · **Plan**: [plan.md](./plan.md) · **Date**: 2026-11-14

Each entry gives the decision, the rationale, and the alternatives considered. Items marked **Unverified** come from third-party pages or from the absence of documentation. Each has a spike or test in [quickstart.md](./quickstart.md) that settles it.

Sources for verified facts: Spring AI 2.0.x reference docs (Google GenAI chat, chat memory, upgrade notes, getting started), Maven Central metadata, and `javap` output on the published Spring AI 2.0.2 jars.

## R1. Versions

- **Decision**: Java 21, Spring Boot 4.0.9, Spring AI BOM 2.0.2, Maven.
- **Rationale**: The Spring AI docs state that 2.0.x supports Spring Boot 4.0.x and 4.1.x. 2.0.2 is the latest stable release on Maven Central (2.1.0-RC2 is only a release candidate). Java 21 is installed locally (21.0.12), as is Maven 3.9.12. Boot 4.0.x is the conservative pick of the two supported lines; 4.1.2 is also published.
- **Alternatives considered**: Boot 4.1.2 (supported, newer, less proven with this Spring AI line). Spring AI 2.1.0-RC2 (not stable). Gradle (Maven is installed and the skills in this repo assume it).
- **Note**: The "getting started" page still shows `2.0.0` in its BOM snippet although the docs header says 2.0.2. Use 2.0.2, which exists on Maven Central.

## R2. Provider integration

- **Decision**: `org.springframework.ai:spring-ai-starter-model-google-genai`, configured with `spring.ai.google.genai.api-key` (Gemini Developer API, which is what Google AI Studio keys use) and `spring.ai.google.genai.chat.model=gemma-4-26b-a4b-it`.
- **Rationale**: The Spring AI page says that setting `api-key` selects the Gemini Developer API instead of Vertex AI, and that the key comes from Google AI Studio. This matches the PRD. Starter and property names come from the 2.0 provider page, as the Spring AI skill requires. The old `spring-ai-vertex-ai-gemini` module is removed in 2.0.
- **Alternatives considered**: Vertex AI mode (needs GCP credentials; the PRD names Google AI Studio). OpenAI-compatible endpoint (a different provider path; would need a constitution-level review).
- **Portability**: Business code uses only `ChatClient`, `ChatOptions`, `Prompt`, and portable options. The Google-specific surface is the starter and properties, per the skill's portability rule.

## R3. Model availability and system-prompt support

- **Decision**: Use `gemma-4-26b-a4b-it` as the model ID and rely on a system prompt. Confirm both in backend spike S1 before building on them.
- **Evidence**: Several third-party pages and a Google AI Studio post say `gemma-4-26b-a4b-it` and `gemma-4-31b-it` are available through the Gemini API with the same `google-genai` SDK, and show `system_instruction` working. Spring AI's chat page lists only Gemini model IDs and does not say other IDs are rejected.
- **Unverified**: No official page I found confirms system instructions for the 26B model specifically (the sample in Google's announcement used the 31B model). Earlier Gemma generations on this API rejected system instructions, so this is worth one real call.
- **Fallback if S1 fails**: fold the system prompt into a leading user turn with a small custom advisor. Do not change model or provider, which needs a constitution-level review.

## R4. Thinking output must not reach customers

- **Decision**: Keep thought output off, and check in spike S1 that replies contain only the answer.
- **Rationale**: The Gemini API docs show `thinking_config` for Gemma 4. Spring AI exposes `include-thoughts` and thinking options on Google GenAI, so a misconfiguration could surface reasoning text in `getText()`. Leaking reasoning would break scope and tone control.
- **Unverified**: Default behavior for this model through Spring AI. S1 includes an assertion that the reply has no thought content.

## R5. Conversation memory

- **Decision**: `MessageChatMemoryAdvisor` over `MessageWindowChatMemory` with `maxMessages` from `caramel.chat.memory.max-messages` (default 20, the Spring AI default), over a custom bounded repository (R6). The conversation ID is the validated `sessionId`, passed per request as `ChatMemory.CONVERSATION_ID`.
- **Rationale**: Matches the PRD and Principle V. In 2.0 the conversation ID is mandatory and has no default; a missing ID throws. The window always keeps system messages and evicts whole turns, so the actual count can be below the configured maximum. A window smaller than one turn can evict everything but the newest message, so the configured value must be at least 2. The plan validates `max-messages >= 2` at startup.
- **Verified in the 2.0.2 jars**: `ChatMemory` has `add`, `get`, `clear(String)`; `MessageWindowChatMemory.Builder` has `chatMemoryRepository(...)` and `maxMessages(int)`.
- **Alternatives considered**: Resending history by hand against `ChatModel` (more code, same result). `PromptChatMemoryAdvisor` (removed in 2.0).

## R6. Bounded session store

- **Decision**: Implement `ChatMemoryRepository` (four methods: `findConversationIds`, `findByConversationId`, `saveAll`, `deleteByConversationId`, verified with `javap`) on top of a Caffeine cache with `expireAfterAccess` (default 30 minutes) and `maximumSize` (default 1,000 sessions).
- **Rationale**: The default in-memory repository is an unbounded map. Without expiry, every abandoned tab leaks a conversation, which conflicts with the cost-bounded principle and with FR-003 (nothing kept for later sessions).
- **Consequence**: Under heavy load the oldest idle sessions are dropped first, and a returning customer then loses context. The assistant still replies normally.
- **Alternatives considered**: Default repository (unbounded). `@Scheduled` sweeper over a `ConcurrentHashMap` (more code than Caffeine). JDBC or Redis repositories (persistence is out of scope for v1).

## R7. Session identity

- **Decision**: The browser generates a random UUID per page load and keeps it in memory only. The backend accepts only a well-formed UUID.
- **Rationale**: A conversation belongs to one browser session (PRD §4). Keeping the ID in memory means a reload starts a fresh conversation, which matches the spec's edge case that earlier messages are not restored. Persisting it in `sessionStorage` would leave the server remembering a conversation the UI no longer shows. Strict UUID validation bounds key size and stops guessable IDs. A random UUID is unguessable, so one customer cannot join another's conversation, and the API never returns history.
- **Alternatives considered**: `sessionStorage` (mismatch after reload). Server-issued session cookie (adds an endpoint and state; changes the contract).

## R8. System prompt, scope and the knowledge gap

- **Decision**: A server-side template (`prompts/support-system.st`) with these sections, filled from configuration:
  1. Role: Caramel AI technical support for LLM inferencing.
  2. Scope: answer only inferencing support questions; decline others politely and say what it can help with.
  3. Hand-off: for anything unresolved, account actions, billing and refunds, or uncertain Caramel-specific facts, say so and quote `caramel.support.contact` verbatim.
  4. No invented facts: never state Caramel features, limits, prices or availability unless they appear in the provided facts block.
  5. Optional blocks, omitted when blank: topics list, tone, facts.
- **Rationale**: Principles II and III. Blank defaults for topics and tone respect "undecided items MUST NOT be assumed". A verbatim contact placeholder makes hand-off behavior testable with a plain string match.
- **Important limitation**: v1 has no Caramel knowledge source (RAG, docs, or API access are not in the PRD). The model can explain general inferencing concepts but knows nothing specific about Caramel's service. The prompt therefore forces a hand-off for Caramel-specific facts. This protects accuracy but limits how many tickets the assistant can resolve. Raised as item 6 in the plan.
- **Prompt injection**: A system prompt reduces but cannot eliminate attempts to override the role. The live-eval question set includes injection attempts, and the pass rate is recorded rather than assumed to be 100%.

## R9. Failure mapping

- **Decision**: One `@RestControllerAdvice` returns `application/problem+json` (Spring `ProblemDetail`) with a fixed friendly `detail` and a stable `code`:

  | Condition | HTTP status | `code` |
  |-----------|-------------|--------|
  | Blank, oversized or malformed request | 400 | `INVALID_REQUEST` |
  | Provider rate limit (429) | 429 | `RATE_LIMITED` |
  | Provider 5xx or network failure | 503 | `UNAVAILABLE` |
  | Provider call exceeds the time limit | 504 | `TIMEOUT` |
  | Empty or unusable reply | 502 | `EMPTY_REPLY` |
  | Anything else | 500 | `INTERNAL` |

- **Rationale**: Principle IV and FR-011. The detail text is chosen by the backend from the `code`, never from the exception message, so provider payloads and keys cannot reach the client. `ProblemDetail` is the standard Spring Boot error shape. The frontend shows `detail` and falls back to a generic message if the body is not parseable (for example an HTML error from a proxy).
- **Unverified**: Which exception types the Google GenAI client throws for 429, 5xx and timeouts through Spring AI 2.0.2. The plan classifies by walking the cause chain for the SDK's API exception and its status code. Spike S2 observes real types for what can be triggered safely (invalid key, invalid model). Unit tests mock `ChatModel` throwing those types. 429 handling relies on SDK source inspection, since forcing a real 429 would burn quota.

## R10. Reading the key from `.env`, and the shared-file risk

- **Decision**: `spring.config.import=optional:file:../.env[.properties]` from `backend/`, and `spring.ai.google.genai.api-key=${GOOGLE_AI_API_KEY}` with no default. A committed `.env.example` shows the variable name with no value.
- **Rationale**: Spring Boot imports `.env` files as properties, which matches the PRD (§9). A missing key fails startup with a placeholder-resolution error that does not print secrets.
- **Risk found**: The existing `.env` currently holds `GITHUB_PAT` and no `GOOGLE_AI_API_KEY`, so it is shared with tooling. Importing the whole file puts the GitHub token into the Spring environment, where it could leak through actuator `env` or `configprops`, or through a debug log of properties. **Mitigation**: no actuator dependency in v1, a test that fails if `spring-boot-starter-actuator` is on the classpath, and `check-secrets.sh` scanning logs. If the owner prefers, the key can instead be exported by the shell, so the backend never loads the file.
- **Verified**: `.env` is ignored by the git-root `.gitignore` (`git check-ignore -v .env` matches `**/.env`), and neither `.env` nor `.mcp.json` appears in git history.

## R11. Frontend

- **Decision**: Vite + React + strict TypeScript. Conversation state is one `useChat` hook with states `idle`, `loading` and `error`. The input is disabled while a reply is pending, and a failed message stays in the input box. A Vite dev proxy forwards `/api` to `localhost:8080`.
- **Rationale**: The spec requires a loading indicator, a clear error, ordered messages, no empty sends, no sends while pending, and a retained message after failure. The proxy means no CORS setup and no backend URL baked into the bundle. Build-time environment variables are never used, so a key cannot end up in the bundle.
- **Guidance to follow at implementation**: the `vercel-react-best-practices` skill in this repo. It is used for React patterns only, since this app is not Next.js.
- **Alternatives considered**: Create React App (deprecated). Next.js (server rendering is unneeded and would blur the frontend/backend split).

## R12. Streaming (milestone 4)

- **Decision**: A separate `POST /api/chat/stream` returning `text/event-stream`, built on `ChatClient`'s `stream()`. The browser reads it with `fetch` and a `ReadableStream`, because `EventSource` cannot send a POST body. Events are `token`, `done` and `error`. See [contracts/chat-stream.md](./contracts/chat-stream.md).
- **Rationale**: Principle V says streaming must not complicate the first contract, so it is a second endpoint, and the single-reply endpoint remains the P0 path and the fallback. Spring MVC supports `Flux` return values for SSE, so no switch to WebFlux is needed.
- **Open check**: that the memory advisor stores a streamed turn once, and does not store a partial turn if the stream fails midway (spec User Story 6, scenario 2). Verified by a milestone 4 test.

## R13. New chat (milestone 4)

- **Decision**: New chat is client-side. The UI clears its messages and generates a new `sessionId`. There is no backend endpoint.
- **Rationale**: It is the simplest design that satisfies FR-014 and keeps the API to one contract. The assistant cannot reach the old conversation because it is keyed by the old ID.
- **Trade-off**: The old conversation's memory is not erased at that moment; it expires through the idle timeout (R6). Spec FR-014 says "clears the current conversation and its memory". If the owner wants immediate erasure, add `DELETE /api/chat/{sessionId}` calling `ChatMemory.clear(...)` (verified to exist); this is a contract change that must be made in the spec and both projects together.

## R14. Provider quota and data terms

- **Quota**: Google's current rate-limit documentation no longer lists per-model limits. It points to the rate-limit view in Google AI Studio, which shows limits per project. Search results found no official Gemma 4 26B figures. Unofficial blog figures for Flash-class free tiers (roughly 10 requests per minute) are not reliable for this model. **The owner must read the real numbers from their AI Studio project** (PRD §12 Q4). The design assumes 429 will happen and handles it (R9); a per-client request limiter is not included in v1 (see Risks).
- **Data terms, unverified**: One source says Gemma 4 on the Gemini API is free tier only, with no paid tier. Free-tier terms for Google's APIs have historically allowed using content to improve their products. If that holds here, customer chat content (which may include pasted logs or code) goes to Google under those terms. This should be checked against Google's current terms before real customers use the chat. Nothing in this plan depends on the answer, but a release decision does.

## R15. Testing approach

- **Decision**: Three tiers.
  1. **Default build, no network**: unit tests on `ChatService` with a mocked `ChatModel` (system prompt present, window cap, per-session isolation, empty-reply handling), `@WebMvcTest` on the controller (validation and every error code, asserting no stack trace, provider text or key in any body), a repository test (expiry, max sessions), and a classpath test that actuator is absent. Frontend Vitest tests for loading, error, retained input, disabled-while-pending, and empty-send blocking.
  2. **`live-eval` profile, opt-in**: the agreed question set against the real model. Deterministic checks where possible (the hand-off reply contains the configured contact text). A rubric check by a second model call for decline behavior, with results reviewed by a person during hardening.
  3. **Secrets gate, every change**: `scripts/check-secrets.sh` scans tracked files, the built frontend bundle and backend logs for API-key patterns and for the actual key value when present in the environment.
- **Rationale**: Constitution Quality Gates need automated P0 tests and question-set coverage for FR-003 and FR-004. The Spring AI skill says not to call the real provider in CI.
- **Recorded later**: The question set size, pass rate and response-time targets are defined during testing and written into the spec when decided (PRD §6, §10).

## R16. Risks not mitigated in v1

- **No per-client rate limiting**. With no login, one client could use up the shared provider quota. Out of scope (no accounts, no analytics), but worth revisiting after the quota is known.
- **Single instance only**. Sessions live in one process's memory.
- **Scope enforcement is prompt-based**. There is no separate classifier, so a determined user may occasionally get an off-topic answer. The live-eval set measures this.

## Spike results (2026-11-14, run against the real model)

These replace the "Unverified" notes in R3, R4 and R9 above.

### S1: model, system prompt and reasoning (R3, R4): confirmed, with three corrections

- `gemma-4-26b-a4b-it` is accepted by the Spring AI Google GenAI starter, and a system prompt is accepted and obeyed. The fallback in R3 is not needed.
- **The reasoning arrives as its own response part.** Spring AI exposes it as a separate `Generation` whose assistant message has metadata `isThought=true`. The first generation is the reasoning, so `ChatClient...content()` returns the scratchpad and the memory advisor stores both parts. Without a fix, customers would have seen text such as "User asks: … Constraint: … Self-check: yes". Fixed by `ModelThoughts` (reply built from non-thought parts only) and by the memory store dropping thought messages.
- **The reasoning can eat the whole output budget.** With `max-output-tokens: 1024`, some questions came back as a single reasoning generation with `finish=MAX_TOKENS` and no answer. Replies also took 20+ seconds.
- **`include-thoughts=false` does not help**, and `thinking-level=LOW` and `thinking-budget=0` are rejected by this model (HTTP 400: "not supported for this model"). **`thinking-level=MINIMAL` is accepted** and returns an empty reasoning part, so the answer is complete. Latency fell from about 24 s to about 10 s for long answers and to about 1 s for declines. Configured in `application.yml`, with `max-output-tokens: 2048`.
- Instructing the model in the prompt to output only the final reply did not stop the reasoning (3 of 3 tries still began with a scratchpad).

### S2: provider failures (R9): confirmed

| Failure | What is thrown | Provider status | Classified as |
|---------|----------------|-----------------|---------------|
| Rejected API key | `RuntimeException("Failed to generate content")` caused by `com.google.genai.errors.ClientException` | 400 | `UNAVAILABLE` |
| Unknown model id | same chain | 404 | `UNAVAILABLE` |

- Spring AI wraps SDK errors in a plain `RuntimeException`, so the classifier walks the cause chain. `ApiException.code()` is the HTTP status. `GenAiIOException` wraps network failures.
- A real 429 and a real timeout were not triggered, to avoid spending quota. Those paths are covered by unit tests built from the SDK's real exception classes (`ChatFailureClassifierTest`).
- Spring AI exposes no timeout property for this client. The SDK's `HttpOptions` has a `timeout()`, but it is not reachable through configuration, so the service enforces `caramel.chat.request-timeout` itself (virtual thread plus a timed wait).

### Environment notes

- Port 8080 on the development machine is used by another service (Jenkins). Run the backend with `--server.port=8081` and start the frontend with `BACKEND_URL=http://localhost:8081`.
