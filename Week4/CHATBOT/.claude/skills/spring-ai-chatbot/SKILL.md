---
name: spring-ai-chatbot
description: Build Java / Spring Boot chatbots with Spring AI 2.0.2. Use when implementing AI chat endpoints, calling an LLM with ChatModel or ChatClient, streaming replies (Flux, SSE), building Prompts from System/User/Assistant messages, tuning ChatOptions (model, temperature, max tokens), configuring or switching LLM providers (OpenAI, Anthropic, Ollama, Bedrock, Google AI Studio / GenAI, OpenRouter, Mistral), or handling API keys and errors in a Spring AI backend.
---

# Spring AI Chatbot (v2.0.2)

Source of truth: https://docs.spring.io/spring-ai/reference/api/chatmodel.html (stable 2.0.2).
The Chat Model page does **not** list starter artifact names, property names, or deprecations. Take those from the per-provider page and the "Upgrade Notes" page. Never guess them. If you can't check, say so and leave a `TODO: verify` in the code.

## 1. Core API

```java
public interface ChatModel extends Model<Prompt, ChatResponse>, StreamingChatModel {
    default String call(String message) {...}
    ChatResponse call(Prompt prompt);
}
public interface StreamingChatModel extends StreamingModel<Prompt, ChatResponse> {
    default Flux<String> stream(String message) {...}
    Flux<ChatResponse> stream(Prompt prompt);
}
```

`ChatResponse` holds `getResults()` (a `List<Generation>`) and `getMetadata()`. Each `Generation` has `getOutput()` (an `AssistantMessage`) and `getMetadata()`. `getResult()` is the first generation.

### Synchronous

```java
@Service
public class ChatService {
    private final ChatModel chatModel;               // constructor injection

    public ChatService(ChatModel chatModel) { this.chatModel = chatModel; }

    public String quick(String text) {
        return chatModel.call(text);                 // simple String in/out
    }

    public String reply(Prompt prompt) {
        ChatResponse response = chatModel.call(prompt);
        Generation first = response.getResult();     // first of getResults()
        return first.getOutput().getText();          // text of the AssistantMessage
    }
}
```

### Streaming (reactive)

```java
public Flux<String> streamText(String text) {
    return chatModel.stream(text);                   // Flux<String>
}

public Flux<ChatResponse> streamFull(Prompt prompt) {
    return chatModel.stream(prompt);                 // chunks plus metadata
}
```

Expose it as server-sent events:

```java
@PostMapping(path = "/api/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
Flux<String> stream(@RequestBody ChatRequest req) {
    return chatService.streamText(req.message());
}
```

Requires `spring-boot-starter-webflux`, or Spring MVC with reactive return-type support. Don't call `.block()` inside a reactive pipeline.

### Prompts and roles

`Prompt` is a list of `Message` objects plus optional `ChatOptions`. A message's role is its `MessageType`. Use the concrete types:

```java
Prompt prompt = new Prompt(List.of(
    new SystemMessage("You are Caramel AI support. Answer only LLM inference questions."),
    new UserMessage("Why is my request timing out?"),
    new AssistantMessage("Which model and region are you calling?"),   // earlier turn
    new UserMessage("gemma, us-central")));
```

- Put the persona and scope rules in the `SystemMessage`, once, at the start.
- For models with no distinct roles, `UserMessage` is the default.
- `Content` exposes `getText()` and `getMetadata()`. Multimodal messages also expose `getMedia()` (`MediaContent`).
- `ChatModel` is stateless. To get conversation memory, resend history (the app builds the list per `sessionId`, capped to the last N messages), or use `ChatClient` with a chat-memory advisor.

## 2. Configuration and options

**Startup defaults** go in `application.yml` or `application.properties`, using the property keys from the provider's page. They apply to every call:

```yaml
spring:
  ai:
    <provider-prefix>:          # from the provider page
      api-key: ${PROVIDER_API_KEY}
      chat:
        options:
          model: <model-id>
          temperature: 0.3
          max-tokens: 512
```

**Portable runtime options** (`ChatOptions`): `getModel`, `getFrequencyPenalty`, `getMaxTokens`, `getPresencePenalty`, `getStopSequences`, `getTemperature`, `getTopK`, `getTopP`, `mutate()`. Providers add their own (OpenAI has `logitBias`, `seed`, `user`).

**Override rules**

| Path | Behavior |
|---|---|
| `ChatModel.call/stream(Prompt)` with options on the Prompt | The options must be a **full set** and **completely replace** the startup options. Anything you leave out is not inherited. |
| `Prompt` with `null` options | Falls back to the model's startup defaults. |
| `ChatClient` | **Incremental**. A "delta" customizer overrides only the fields you set per request. |

```java
// Full override on the ChatModel path
ChatOptions opts = ChatOptions.builder().model("...").temperature(0.0).maxTokens(256).build();
chatModel.call(new Prompt(messages, opts));

// Delta override on the ChatClient path
chatClient.prompt().user(text).options(ChatOptions.builder().temperature(0.0)).call().content();
```

Check the exact `.options(...)` overload against the 2.0.2 Javadoc before relying on it. If you need to tweak only one field on the `ChatModel` path, take the defaults and call `mutate()`. Don't hand-build a partial options object.

## 3. Provider portability

Write business code against `ChatModel`, `StreamingChatModel`, `ChatClient`, `Prompt`, and `ChatOptions` only. Swapping providers should change the **starter dependency and properties, not the Java**.

Providers with Chat Model pages: OpenAI, Anthropic, Ollama, Amazon Bedrock (Converse), Google GenAI (Google AI Studio / Vertex), Mistral AI, Azure OpenAI, DeepSeek, Groq, and others. OpenRouter is OpenAI-API-compatible, so it is typically reached through the OpenAI starter with a different `base-url` and key. Confirm that on the OpenRouter or OpenAI page.

Rules:
- Use **one** chat starter per app, or qualify beans (`@Qualifier`) if you really need several.
- Don't import provider-specific classes (`OpenAiChatOptions`, `AnthropicChatOptions`) in shared code. If you need one, isolate it in a single adapter class.
- Use only the portable `ChatOptions` fields when the code must work on every provider. Provider-only options are silently unsupported elsewhere.
- Starter artifact IDs and property prefixes changed across 1.0, 1.x, and 2.0. Copy them from the provider page for 2.0.2.

## 4. Best practices and guardrails

- **Injection:** Constructor injection of `ChatModel` / `ChatClient.Builder`. No field `@Autowired`, no `new XxxChatModel(...)` in app code. Let auto-configuration build it.
- **Secrets:** The API key comes from an environment variable (`${GOOGLE_AI_API_KEY}` style placeholder) and is read only by the backend. Never hard-code it. Never put it in a frontend bundle, in git, or in logs. Keep `.env` gitignored.
- **Errors:** Catch provider failures (rate limit, 5xx, timeout) at the service or controller-advice layer and return a friendly message with an appropriate status code. Don't leak stack traces or provider error bodies. For streams, use `.onErrorResume(...)`.
- **Cost:** Cap history to the last N messages. Set `max-tokens`. Keep the system prompt short.
- **Scope and escalation:** Enforce scope in the `SystemMessage`. Don't invent support emails or URLs in prompts or code.
- **Testing:** Mock `ChatModel` (a plain interface) in unit tests. Don't call the real provider in CI.
- **Avoid deprecated or outdated patterns:**
  - Pre-1.0 starter names such as `spring-ai-openai-spring-boot-starter`. Use the names on the 2.0.2 provider pages.
  - `getContent()` on messages and outputs. Use `getText()`.
  - Hand-constructing provider model classes instead of using auto-configuration.
  - Old milestone or snapshot repositories. 2.0.2 is on Maven Central.
  - Assuming 1.x APIs still exist. Skim the Upgrade Notes page before copying older blog or Stack Overflow code.
  - Returning raw `ChatResponse` from REST endpoints. Map it to your own DTO, for example `record ChatReply(String reply)`.

## 5. Checklist for a new chat endpoint

1. Add the provider starter and the BOM or version for 2.0.2 (from the docs).
2. Add the `spring.ai.*` properties with an env-var API key.
3. Write a service that builds a `Prompt` (system message, bounded history, new user message) and calls `ChatModel`.
4. Add a controller that takes `{sessionId, message}` and returns a DTO. Add a streaming variant only when asked.
5. Add error handling that returns a friendly message.
6. Add a unit test with a mocked `ChatModel`.
