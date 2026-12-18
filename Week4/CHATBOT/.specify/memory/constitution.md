<!--
Sync Impact Report
- Version change: (unfilled template) → 1.0.0
- Modified principles: none renamed; all five template slots filled for the first time
  - [PRINCIPLE_1_NAME] → I. Secrets Stay Server-Side
  - [PRINCIPLE_2_NAME] → II. Scoped Assistant
  - [PRINCIPLE_3_NAME] → III. Honest Hand-Off
  - [PRINCIPLE_4_NAME] → IV. Resilient and Transparent Failures
  - [PRINCIPLE_5_NAME] → V. Cost-Bounded, Simple by Default
- Added sections: Technology & Product Constraints; Development Workflow & Quality Gates
- Removed sections: none
- Deferred TODOs:
  - Resolver .specify/scripts/bash/resolve-template.sh was not run (user declined the shell
    command); the on-disk template was used as the scaffold. Re-run if preset layers exist.
  - Open questions from prd.md §12 intentionally left undecided (see Governance).
- Source: prd.md (Draft v0.1, 2026-10-31) and CLAUDE.md
-->
# Caramel AI Tech Support Chat Assistant Constitution

## Core Principles

### I. Secrets Stay Server-Side (NON-NEGOTIABLE)
`GOOGLE_AI_API_KEY` MUST be read from `.env` by the backend only. It MUST NOT appear in the
frontend bundle, in any API response, in logs, or in git history. `.env` MUST remain git-ignored.
Tokens in `.mcp.json` MUST NOT be copied into code, docs, commits, or chat output.
Rationale: a leaked key means uncontrolled spend and abuse; PRD §10 makes "no key in the
bundle or git history" a success criterion.

### II. Scoped Assistant
The assistant MUST answer only LLM inferencing support questions for Caramel AI and MUST
politely decline everything else (FR-3). The scope and role MUST be defined in the backend
system prompt, not in the client. Login, account lookup, billing, refunds, account management,
voice, image input, and cross-session history are out of scope for v1 and MUST NOT be added
without a PRD amendment.
Rationale: an on-topic, predictable assistant is the product goal (PRD §3).

### III. Honest Hand-Off
When the assistant cannot resolve an issue, its reply MUST tell the user how to reach human
support (FR-4). The escalation channel is undecided, so code, prompts, and docs MUST NOT invent
a support email, ticket URL, or phone number; they MUST use a clearly marked configurable
placeholder until the channel is chosen. The assistant MUST NOT fabricate Caramel AI facts
(features, limits, pricing); when unsure it MUST say so and hand off.
Rationale: a wrong answer or fake contact detail is worse than an honest escalation.

### IV. Resilient and Transparent Failures
If Google AI Studio is unavailable, times out, or rate-limits, the backend MUST return a
friendly, non-technical error and MUST NOT fail silently or expose stack traces, provider
payloads, or keys. The UI MUST show a loading indicator while waiting and a clear message on
errors (FR-5). Each failure path MUST have a test.
Rationale: users must always know whether their message is being handled.

### V. Cost-Bounded, Simple by Default
Conversation memory MUST be a Spring AI message window capped at a fixed, configurable number
of recent messages per `sessionId`. The API contract is `POST /api/chat` with
`{ "sessionId", "message" }` returning `{ "reply" }`; changes to it MUST be reflected in the spec
and both projects together. Streaming (FR-6) and new-chat (FR-7) belong to the hardening
milestone and MUST NOT complicate the first contract. Start with the simplest design that meets
a P0 requirement; added complexity MUST be justified in the plan.
Rationale: small requests control cost, and a stable contract lets frontend and backend
progress independently.

## Technology & Product Constraints

- Frontend: React + TypeScript chat UI. Backend: Java + Spring Boot with Spring AI `ChatClient`.
- Model: `gemma-4-26b-a4b-it` via Google AI Studio. Changing model or provider requires a
  constitution-level review.
- A conversation is scoped to one browser session identified by `sessionId`; nothing persists
  across sessions in v1.
- Real build, lint, and test commands MUST be added to CLAUDE.md once projects are scaffolded.
- Response-time targets and the test question set (size and pass rate) are defined during
  testing and MUST be recorded in the spec when decided.

## Development Workflow & Quality Gates

- Work follows PRD milestones in order: backend spike, chat API, frontend, hardening.
- `prd.md` is the source of truth for scope and FR-1 to FR-7; specs and plans MUST trace to it.
- Every change MUST pass a secrets check (no keys in code, bundle, or commits) before merge.
- P0 requirements MUST have automated tests; scope-decline (FR-3) and hand-off (FR-4)
  behavior MUST be covered by the agreed inferencing test question set.
- Open questions in `prd.md` §12 MUST be answered by the user before being hard-coded.

## Governance

This constitution supersedes other practices for this project. Amendments MUST be proposed in
writing, state the rationale and affected principles, be approved by the project owner, and
include a migration plan for existing specs and code. Versioning follows semantic versioning:
MAJOR for removing or redefining a principle, MINOR for adding a principle or materially
expanding guidance, PATCH for clarifications and wording fixes. Every spec, plan, and pull
request review MUST verify compliance with these principles, and deviations MUST be justified
in writing. Undecided items (support topics, escalation path, tone and brand voice, Google AI
Studio rate limits and quotas) are tracked in `prd.md` §12 and MUST NOT be assumed. Use
`CLAUDE.md` for runtime development guidance.

**Version**: 1.0.0 | **Ratified**: 2026-11-14 | **Last Amended**: 2026-11-14
