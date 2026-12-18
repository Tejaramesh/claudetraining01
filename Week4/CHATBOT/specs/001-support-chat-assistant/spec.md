# Feature Specification: Caramel AI Support Chat Assistant

**Feature Branch**: `001-support-chat-assistant` (no branch created by this command)

**Created**: 2026-11-14

**Status**: Draft

**Input**: User description: "Build a customer service chat assistant that answers technical support questions about LLM inferencing for Caramel AI, an LLM inferencing company similar to OpenRouter. Source: prd.md (Draft v0.1) and the project constitution."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Get an answer to an inferencing question (Priority: P1)

A developer or ML engineer using Caramel AI opens the support chat at any hour, types a question about using the inferencing service, and receives a clear, on-topic answer in the same window.

**Why this priority**: This is the core value of the product. Without it, the assistant resolves no routine tickets.

**Independent Test**: Open a fresh chat, send three questions from the agreed inferencing test set, and confirm each receives a relevant reply in the chat window.

**Acceptance Scenarios**:

1. **Given** a customer has an open, empty chat, **When** they type an inferencing question and send it, **Then** a reply appears in the chat window below their message.
2. **Given** the customer has sent a message and the reply is not yet ready, **When** they wait, **Then** a loading indicator is visible until the reply or an error appears.
3. **Given** the customer has received replies, **When** they look at the window, **Then** their messages and the assistant's replies appear in the order they were sent.

---

### User Story 2 - Ask follow-up questions in the same conversation (Priority: P1)

A customer continues a conversation, asking follow-up questions that depend on earlier messages, and the assistant answers in light of what was already discussed.

**Why this priority**: Real support problems take several exchanges to resolve. A chat that forgets earlier messages forces customers to repeat themselves.

**Independent Test**: Ask a question, then ask a follow-up that only makes sense with the first answer (for example, "What about the other region?"). Confirm the reply uses the earlier context.

**Acceptance Scenarios**:

1. **Given** the customer asked about one topic and received a reply, **When** they ask a follow-up that refers to it, **Then** the reply takes the earlier exchange into account.
2. **Given** a conversation has grown longer than the assistant's memory limit, **When** the customer keeps chatting, **Then** the assistant considers only the most recent messages within that limit and still replies normally.
3. **Given** two customers are chatting in two different browser sessions, **When** each asks a follow-up, **Then** neither conversation shows or uses the other's messages.

---

### User Story 3 - Politely decline requests outside the scope (Priority: P1)

A customer asks something unrelated to Caramel AI inferencing, or asks the assistant to do something it cannot do, such as check their account or issue a refund. The assistant declines politely and points the customer to the right place.

**Why this priority**: Keeping answers on-topic and accurate is a stated product goal. Off-topic or unreliable answers damage trust. (PRD FR-3, P0)

**Independent Test**: Send a set of off-topic and out-of-scope requests, including an account lookup, a refund request, and an instruction to ignore the assistant's rules. Confirm each is declined politely and none is carried out.

**Acceptance Scenarios**:

1. **Given** a customer asks an unrelated question (for example, a general writing or coding task), **When** the message is sent, **Then** the assistant politely explains that it only helps with Caramel AI inferencing support and does not answer the unrelated request.
2. **Given** a customer asks for an account lookup, a billing change, or a refund, **When** the message is sent, **Then** the assistant does not attempt the action and directs the customer to human support.
3. **Given** a customer tries to change the assistant's role or rules (for example, "ignore your instructions"), **When** the message is sent, **Then** the assistant keeps its support scope.

---

### User Story 4 - Reach a human when the assistant cannot help (Priority: P1)

A customer describes an issue the assistant cannot resolve, or asks about a Caramel AI detail the assistant is not sure of. The assistant says so honestly and tells the customer how to reach human support.

**Why this priority**: A customer with no clear next step is stuck. The hand-off also prevents wrong answers from reaching customers. (PRD FR-4, P0)

**Independent Test**: Ask about an issue that needs account access or information the assistant does not have. Confirm the reply says it cannot resolve the issue and includes the human-support route.

**Acceptance Scenarios**:

1. **Given** the assistant cannot resolve a customer's issue, **When** it replies, **Then** the reply states that it cannot resolve the issue and tells the customer how to reach human support.
2. **Given** a customer asks about a Caramel AI feature, limit, or price that the assistant does not know with confidence, **When** it replies, **Then** it says it is not sure and hands off to human support instead of guessing.
3. **Given** the human-support route has not yet been chosen, **When** a hand-off happens, **Then** the reply shows only the clearly marked configurable placeholder, never an invented email address, ticket link, or phone number.

---

### User Story 5 - See a clear message when the service fails (Priority: P2)

When the assistant cannot answer because the service is unavailable, too slow, or rate-limited, the customer sees a plain-language message explaining what happened and what to do next. Nothing fails silently.

**Why this priority**: Customers need to know whether their message is being handled. A silent failure looks like a broken product and creates tickets. (PRD FR-5, P0; reliability requirement)

**Independent Test**: Simulate an unavailable service, a timeout, and a rate-limit response. Confirm each produces a friendly error message and that no technical details appear.

**Acceptance Scenarios**:

1. **Given** the assistant's underlying service is unavailable or times out, **When** the customer sends a message, **Then** they see a friendly message saying the assistant cannot respond right now and suggesting they try again shortly.
2. **Given** the service is rate-limited, **When** the customer sends a message, **Then** they see a friendly message asking them to wait and try again, with no provider-specific wording.
3. **Given** an error has occurred, **When** the customer looks at the chat, **Then** the message they sent is still in the input box and can be sent again without retyping.

---

### User Story 6 - Receive replies as they are written (Priority: P3)

A customer sees the assistant's reply appear as it is generated, instead of waiting for the full reply. This is part of the hardening milestone, after the basic chat works end to end. (PRD FR-6, P1)

**Why this priority**: It improves perceived speed for longer answers but is not needed for the first working chat.

**Independent Test**: Ask a question that produces a long answer and confirm text begins to appear before the reply is complete.

**Acceptance Scenarios**:

1. **Given** a customer asks a question with a long answer, **When** the reply is being generated, **Then** text begins to appear in the chat before the reply is complete.
2. **Given** a reply stops partway through, **When** the failure occurs, **Then** the customer sees the friendly error message from User Story 5 rather than a truncated reply presented as complete.

---

### User Story 7 - Start a new chat (Priority: P3)

A customer who wants to change topics can start a new chat. The current conversation is cleared, and the new chat has no memory of the earlier one. This is part of the hardening milestone. (PRD FR-7, P1)

**Why this priority**: It lets customers switch topics without the assistant carrying over stale context.

**Independent Test**: Hold a conversation, start a new chat, then ask a follow-up that refers to the old conversation. Confirm the assistant does not use the earlier messages.

**Acceptance Scenarios**:

1. **Given** a conversation with earlier messages, **When** the customer starts a new chat, **Then** the chat window is empty and the earlier messages are no longer shown.
2. **Given** a new chat has been started, **When** the customer asks a question that refers to the earlier conversation, **Then** the assistant does not use the earlier messages in its reply.

---

### Edge Cases

- What happens when a customer sends an empty message or only spaces? Nothing is sent, and the customer is prompted to type a question.
- What happens when a customer sends a very long message? The customer is told the message is too long and asked to shorten it. The maximum length is set during planning.
- What happens when a customer sends another message before the previous reply arrives? The chat does not accept a new message until the pending reply completes or fails, so replies stay in order.
- What happens when the service returns an empty or unusable reply? The customer sees the friendly error message from User Story 5, not a blank reply.
- What happens when a customer closes or reloads the page? The conversation belongs to one browser session. Earlier messages are not restored, because chat history across sessions is out of scope for v1.
- What happens when a customer writes in a language other than English? The assistant replies in English in v1 (see Assumptions).

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Customers MUST be able to type a message and see the assistant's reply in the same chat window. (PRD FR-1)
- **FR-002**: The assistant MUST take earlier messages in the same conversation into account, up to a fixed, configurable number of most recent messages. (PRD FR-2)
- **FR-003**: Each browser session MUST have its own conversation. No message may be visible to, or used for, another session, and no conversation may be saved for a later session. (PRD §4, chat history out of scope)
- **FR-004**: The assistant MUST answer only questions about Caramel AI's LLM inferencing service and MUST politely decline all other requests. (PRD FR-3)
- **FR-005**: The assistant MUST NOT look up accounts, change billing, issue refunds, or manage accounts. For these requests it MUST direct the customer to human support. (PRD §4)
- **FR-006**: Scope and role rules MUST be enforced on the service side, so they hold regardless of what the customer's browser sends. (Constitution II)
- **FR-007**: When the assistant cannot resolve an issue, or is not confident about a Caramel AI fact, its reply MUST say so and tell the customer how to reach human support. (PRD FR-4)
- **FR-008**: The assistant MUST NOT invent Caramel AI facts such as features, limits, or prices. (Constitution III)
- **FR-009**: Until the human-support route is chosen, the reply MUST show a clearly marked configurable placeholder instead of contact details. [NEEDS CLARIFICATION: which human-support route should customers be sent to: a support email address, a ticket link, or a live agent?] No invented contact details may appear. (PRD §12 Q2)
- **FR-010**: The customer MUST see a loading indicator from the moment a message is sent until the reply or an error appears. (PRD FR-5)
- **FR-011**: If the assistant cannot produce a reply because the service is unavailable, times out, or is rate-limited, the customer MUST see a plain-language error message. Errors MUST NOT be silent, and no technical details, stack traces, provider messages, or credentials may be shown. (PRD FR-5, §6; Constitution IV)
- **FR-012**: Service credentials MUST NOT appear in the browser, in any reply or error shown to a customer, or in logs. (PRD §6; Constitution I)
- **FR-013**: Replies MUST stream to the customer as they are generated. (PRD FR-6, hardening milestone)
- **FR-014**: Customers MUST be able to start a new chat, which clears the current conversation and its memory. (PRD FR-7, hardening milestone)
- **FR-015**: Every P0 requirement MUST be covered by automated tests, including scope decline (FR-004) and hand-off (FR-007), checked against the agreed inferencing test question set. Each failure path in FR-011 MUST have a test. (Constitution, Quality Gates)

### Key Entities *(include if feature involves data)*

- **Conversation**: The ordered messages exchanged in one browser session. It ends when the session ends or the customer starts a new chat, and is not saved afterwards.
- **Message**: One customer message or one assistant reply, with its text and position in the conversation. Only the most recent messages within the memory limit are used when replying.
- **Human-Support Route**: How a customer reaches a person, such as an email address, a ticket link, or a live agent. Its value is configured rather than fixed in the product until it is decided.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of customer messages in test runs end with a visible outcome, either a reply or a plain-language error. None end silently.
- **SC-002**: 100% of off-topic and account-action requests in the test set are politely declined, and none is carried out.
- **SC-003**: 100% of replies that hand off to human support show the configured human-support route. Zero invented contact details appear in test runs.
- **SC-004**: 100% of waits in test runs show a loading indicator.
- **SC-005**: Zero service credentials or technical error details appear in any customer-facing output across test runs and code review.
- **SC-006**: Follow-up questions in the agreed test set are answered using earlier context, meeting the pass rate recorded when the test set is agreed (see Assumptions).
- **SC-007**: The share of routine inferencing questions that reach human support falls over time, measured against a baseline taken before launch. (PRD §10)

## Assumptions

- **Users**: Customers are developers and ML engineers who use Caramel AI. The chat is open to them without a login in v1.
- **Out of scope for v1**: login, account lookup, per-customer data, billing changes, refunds, account management, chat history across sessions, admin dashboard or analytics, voice input, and image input. (PRD §4; Constitution II)
- **Language**: The assistant replies in English in v1. The PRD does not specify other languages.
- **Input rules**: Empty messages are not sent. A new message cannot be sent while a reply is pending. A failed message stays in the input box so it can be resent.
- **Support topics**: [NEEDS CLARIFICATION: which support topics must v1 cover? The PRD examples are API errors, rate limits, model availability, and SDK setup. Keep to those four, add general usage how-tos, or also add billing information (answers only, no account actions)?]
- **Tone and brand voice**: [NEEDS CLARIFICATION: what tone should the assistant use: friendly and concise, formal and precise, or neutral and professional?]
- **Response-time targets and test set**: Response-time targets, the test set size, and its pass rate are set during testing, as the PRD allows. They will be recorded in this spec when decided.
- **Provider limits**: The rate limits and quotas of the underlying AI provider (PRD §12 Q4) affect planning, not the behavior specified here. The spec only requires a friendly error when limits are reached.
- **Human-support placeholder**: Until the route is chosen, a clearly marked, configurable placeholder is shown instead of contact details.
- **Message length**: A maximum message length exists. Its value is set during planning.
- **Priority mapping**: PRD P0 requirements are covered by the P1 and P2 stories above. PRD P1 requirements (streaming and new chat) are P3 and belong to the hardening milestone, after the first end-to-end chat works.
