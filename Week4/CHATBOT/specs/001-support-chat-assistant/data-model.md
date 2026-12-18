# Data Model: Caramel AI Support Chat Assistant

**Feature**: [spec.md](./spec.md) · **Plan**: [plan.md](./plan.md)

Nothing here is persisted. Every entity is either a request/response shape, in-memory state, or configuration. Field names match the API contract in [contracts/chat-api.openapi.yaml](./contracts/chat-api.openapi.yaml).

## Entities from the spec

### Conversation (server, in memory)

The ordered messages of one browser session, kept so follow-up questions have context (spec FR-002, FR-003).

| Field | Type | Notes |
|-------|------|-------|
| `conversationId` | string | Equals the request `sessionId` after validation |
| `messages` | ordered list of Message | Only the most recent messages within the window are kept |

**Rules**

- Holds at most `caramel.chat.memory.max-messages` messages (default 20, must be at least 2). Eviction removes whole turns, so the count can be lower than the maximum.
- Expires after `caramel.chat.memory.session-ttl` of inactivity (default 30 minutes).
- At most `caramel.chat.memory.max-sessions` conversations exist at once (default 1,000). The least recently used are dropped first.
- Never written to disk and never shared between sessions.

**Lifecycle**: created on the first message of a new `sessionId` → grows on each exchange → trimmed by the window → removed by idle expiry or size pressure. A new chat in the UI uses a new `sessionId`, and the old conversation ages out the same way (research R13).

### Message (server, in memory)

| Field | Type | Notes |
|-------|------|-------|
| `role` | `USER` or `ASSISTANT` | The system prompt is added on every call and is not stored in the window |
| `text` | string | Customer text is at most `caramel.chat.max-message-length` characters (default 4,000) |

### Human-Support Route (configuration)

| Property | Default | Notes |
|----------|---------|-------|
| `caramel.support.contact` | `[SUPPORT CONTACT NOT YET CONFIGURED]` | Shown verbatim in every hand-off. Must not be replaced with an invented email, URL or phone number. Set once the owner chooses a route |

### Assistant behavior settings (configuration)

These carry the three undecided product questions. None is hard-coded.

| Property | Default | Effect when blank |
|----------|---------|-------------------|
| `caramel.assistant.topics` | blank | The prompt states only "LLM inferencing support for Caramel AI" |
| `caramel.assistant.tone` | blank | The prompt has no tone instruction |
| `caramel.assistant.facts-file` | blank | The prompt has no facts block, so Caramel-specific facts trigger a hand-off |

## API shapes

### ChatRequest

| Field | Type | Required | Validation |
|-------|------|----------|------------|
| `sessionId` | string | yes | Must be a well-formed UUID |
| `message` | string | yes | Not blank after trimming; at most `caramel.chat.max-message-length` characters |

Validation failure returns `400` with code `INVALID_REQUEST`. The response never echoes the offending message.

### ChatReply

| Field | Type | Notes |
|-------|------|-------|
| `reply` | string | Non-blank. A blank or unusable model reply is turned into the `EMPTY_REPLY` error and never returned as a reply |

### ChatError (`application/problem+json`)

| Field | Type | Notes |
|-------|------|-------|
| `status` | integer | HTTP status |
| `title` | string | Short, fixed per code |
| `detail` | string | Friendly, non-technical text shown to the customer. Chosen by `code`, never taken from an exception message |
| `code` | string | One of `INVALID_REQUEST`, `RATE_LIMITED`, `UNAVAILABLE`, `TIMEOUT`, `EMPTY_REPLY`, `INTERNAL` |

Never present: stack traces, provider messages or status bodies, class names, keys, configuration values.

## Frontend state

### ChatMessage

| Field | Type | Notes |
|-------|------|-------|
| `id` | string | Local, for list keys only |
| `role` | `user`, `assistant` or `error` | `error` renders the problem `detail` in the message list |
| `text` | string | |

### Chat state (`useChat`)

| Field | Type | Notes |
|-------|------|-------|
| `sessionId` | string | UUID created in memory on page load; never stored in browser storage (research R7) |
| `messages` | list of ChatMessage | Rendered in send order |
| `status` | `idle`, `loading` or `error` | |
| `draft` | string | Input text; kept after a failed send |

**State transitions**

| From | Event | To | Effect |
|------|-------|----|--------|
| `idle` | send with non-blank draft | `loading` | Append user message, call the API, clear the draft, show the indicator, disable sending |
| `idle` | send with blank draft | `idle` | Nothing sent; prompt to type a question |
| `loading` | reply received | `idle` | Append assistant message, hide the indicator |
| `loading` | problem response or network failure | `error` | Append an `error` message with `detail` (or a generic fallback), restore the draft so it can be resent |
| `error` | send | `loading` | As for `idle` |
| any | new chat (milestone 4) | `idle` | Clear messages and draft, new `sessionId` |

## Validation traceability

| Spec requirement | Where it is enforced |
|------------------|----------------------|
| FR-002, FR-003 (memory, isolation, no persistence) | Conversation rules above; `BoundedChatMemoryRepository` |
| FR-004 to FR-008 (scope, hand-off, no invented facts) | System prompt template and configuration above; `live-eval` tests |
| FR-009 (placeholder contact) | `caramel.support.contact` default; test that no invented contact appears |
| FR-010, FR-011 (loading, friendly errors) | `ChatError` shape; frontend state machine |
| FR-012 (no credentials exposed) | Error shape rules; `scripts/check-secrets.sh` |
| Edge cases (empty, too long, pending, empty reply) | `ChatRequest` validation; frontend transitions; `EMPTY_REPLY` |
