package ai.caramel.support.chat;

import ai.caramel.support.error.ChatFailure;
import ai.caramel.support.error.ChatFailureClassifier;
import jakarta.validation.Valid;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/**
 * Streaming variant of the chat endpoint (milestone 4, contracts/chat-stream.md). A second endpoint,
 * so the first contract {@code POST /api/chat} is unchanged and remains the fallback.
 *
 * <p>Events: {@code token} ({@code {"text": "..."}}), then exactly one terminal event, either
 * {@code done} or {@code error}. Invalid requests fail with a normal 400 problem+json before any
 * stream starts, because validation runs before this method is called.
 */
@RestController
@RequestMapping("/api")
public class ChatStreamController {

    private static final Logger log = LoggerFactory.getLogger(ChatStreamController.class);

    private final ChatService chatService;

    public ChatStreamController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping(path = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<Object>> stream(@Valid @RequestBody ChatRequest request) {
        return chatService.stream(request.sessionId(), request.message())
                .map(text -> event("token", Map.of("text", text)))
                .concatWith(Flux.just(event("done", Map.of())))
                .onErrorResume(error -> {
                    ChatFailure failure = ChatFailureClassifier.classify(error);
                    // Failure code, exception class and numeric provider status only: never the
                    // message, request text, provider body or any key.
                    log.warn("Chat stream failed: code={} exception={} providerStatus={}", failure.code(),
                            error.getClass().getName(), ChatFailureClassifier.providerStatus(error));
                    return Flux.just(event("error", Map.of(
                            "status", failure.status().value(),
                            "code", failure.code(),
                            "detail", failure.detail())));
                });
    }

    private static ServerSentEvent<Object> event(String name, Map<String, ?> data) {
        return ServerSentEvent.<Object>builder().event(name).data(data).build();
    }
}
