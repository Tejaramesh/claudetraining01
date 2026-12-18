# Contract: Streaming Chat (milestone 4)

**Status**: Planned, not part of the first contract. Build only after the single-reply endpoint in [chat-api.openapi.yaml](./chat-api.openapi.yaml) works end to end (constitution Principle V; spec User Story 6, FR-013; PRD FR-6).

`POST /api/chat` stays as is and remains the fallback. This is a second endpoint, so adding it does not change the first contract.

## Request

`POST /api/chat/stream`, `Content-Type: application/json`. Same body, same validation as `POST /api/chat`:

```json
{ "sessionId": "3f2b8c1e-5d4a-4e9b-9a7c-1c2d3e4f5a6b", "message": "..." }
```

Invalid requests return the same `400` `application/problem+json` before any stream starts.

## Response

`200`, `Content-Type: text/event-stream`. The browser reads it with `fetch` and a `ReadableStream`, not `EventSource`, because the request is a POST.

| Event | Data | Meaning |
|-------|------|---------|
| `token` | `{"text": "<next chunk>"}` | Append the chunk to the assistant message being shown |
| `done` | `{}` | The reply is complete; stop the loading state |
| `error` | `{"status": 503, "code": "UNAVAILABLE", "detail": "<friendly text>"}` | The stream failed; the same codes and friendly `detail` text as `ChatError` |

Rules:

- Exactly one terminal event, either `done` or `error`, ends every stream that started.
- After an `error`, the UI replaces the partial text with the friendly message and treats the turn as failed (spec User Story 6, scenario 2). A partial reply is never shown as if complete.
- Failures before the first chunk may instead return an ordinary `problem+json` response with the matching status.
- `detail` is chosen by `code`, exactly as in the single-reply endpoint. No provider text, stack traces or keys.
- Memory: the turn is stored once, after the stream completes. A failed stream stores no partial assistant message. This is checked by a milestone 4 test (research R12).
