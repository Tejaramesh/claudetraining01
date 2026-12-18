package ai.caramel.support.chat;

import ai.caramel.support.config.ChatProperties;
import ai.caramel.support.error.ChatTimeoutException;
import ai.caramel.support.error.EmptyReplyException;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    // The Spring AI call blocks. A virtual thread per call lets us enforce a time limit without
    // tying up a platform thread while we wait.
    private static final ExecutorService CALLS = Executors.newVirtualThreadPerTaskExecutor();

    private final ChatClient chatClient;
    private final Duration requestTimeout;

    @Autowired
    public ChatService(ChatClient chatClient, ChatProperties properties) {
        this(chatClient, properties.chat().requestTimeout());
    }

    public ChatService(ChatClient chatClient, Duration requestTimeout) {
        this.chatClient = chatClient;
        this.requestTimeout = requestTimeout;
    }

    /**
     * Streams the reply as text chunks (the reasoning part is filtered out, chunk by chunk).
     *
     * <p>The memory advisor stores the turn once, after the stream completes; a stream that fails
     * midway leaves no partial assistant message. A stream that yields no answer text fails with
     * {@link EmptyReplyException}; one that stalls longer than the request timeout between chunks
     * fails with a {@link TimeoutException}. Both are mapped to friendly errors by the controller.
     */
    public Flux<String> stream(String sessionId, String message) {
        long start = System.nanoTime();
        return chatClient.prompt()
                .user(message.strip())
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, sessionId))
                .stream()
                .chatResponse()
                .map(ModelThoughts::answerText)
                .filter(text -> !text.isEmpty())
                .timeout(requestTimeout)
                .switchIfEmpty(Flux.error(new EmptyReplyException()))
                .doFinally(signal -> log.info("chat stream session={} signal={} durationMs={}", sessionId, signal,
                        Duration.ofNanos(System.nanoTime() - start).toMillis()));
    }

    /**
     * Sends one customer message to the model and returns the reply text.
     *
     * @throws ChatTimeoutException if the model does not answer within the configured time limit
     * @throws EmptyReplyException  if the model answers with nothing usable
     *
     * <p>Logs only the session id and the duration. Never the message, the reply or any key.
     */
    public String reply(String sessionId, String message) {
        long start = System.nanoTime();
        // Not .content(): that returns the FIRST generation, which for this model is its reasoning.
        Future<String> call = CALLS.submit(() -> ModelThoughts.answerText(chatClient.prompt()
                .user(message.strip())
                // Mandatory in Spring AI 2.0: the conversation id selects this session's memory.
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, sessionId))
                .call()
                .chatResponse()));
        try {
            String reply = call.get(requestTimeout.toMillis(), TimeUnit.MILLISECONDS);
            if (reply == null || reply.isBlank()) {
                throw new EmptyReplyException();
            }
            return reply;
        } catch (TimeoutException e) {
            call.cancel(true);
            throw new ChatTimeoutException();
        } catch (InterruptedException e) {
            call.cancel(true);
            Thread.currentThread().interrupt();
            throw new ChatTimeoutException();
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException(cause);
        } finally {
            log.info("chat reply session={} durationMs={}", sessionId,
                    Duration.ofNanos(System.nanoTime() - start).toMillis());
        }
    }
}
