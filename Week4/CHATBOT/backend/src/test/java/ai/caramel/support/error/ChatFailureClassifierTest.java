package ai.caramel.support.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.genai.errors.ClientException;
import com.google.genai.errors.GenAiIOException;
import com.google.genai.errors.ServerException;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Maps the exception types the Google GenAI SDK really throws (checked with javap on 1.65.0). */
class ChatFailureClassifierTest {

    /** Spring AI wraps SDK failures in a plain RuntimeException ("Failed to generate content"). */
    static RuntimeException wrapped(Throwable cause) {
        return new RuntimeException("Failed to generate content", cause);
    }

    static Stream<Arguments> cases() {
        return Stream.of(
                Arguments.of("429 rate limit", wrapped(new ClientException(429, "RESOURCE_EXHAUSTED", "quota")),
                        ChatFailure.RATE_LIMITED),
                Arguments.of("500 server error", wrapped(new ServerException(500, "INTERNAL", "boom")),
                        ChatFailure.UNAVAILABLE),
                Arguments.of("503 unavailable", wrapped(new ServerException(503, "UNAVAILABLE", "down")),
                        ChatFailure.UNAVAILABLE),
                Arguments.of("504 gateway timeout", wrapped(new ServerException(504, "DEADLINE_EXCEEDED", "slow")),
                        ChatFailure.TIMEOUT),
                Arguments.of("408 request timeout", wrapped(new ClientException(408, "TIMEOUT", "slow")),
                        ChatFailure.TIMEOUT),
                // Our own configuration problems (bad key, unknown model) are not the customer's fault:
                Arguments.of("400 bad key", wrapped(new ClientException(400, "INVALID_ARGUMENT", "API key not valid")),
                        ChatFailure.UNAVAILABLE),
                Arguments.of("404 unknown model", wrapped(new ClientException(404, "NOT_FOUND", "no model")),
                        ChatFailure.UNAVAILABLE),
                Arguments.of("network failure", wrapped(new GenAiIOException("io", new IOException("reset"))),
                        ChatFailure.UNAVAILABLE),
                Arguments.of("socket timeout inside an IO wrapper",
                        wrapped(new GenAiIOException("io", new SocketTimeoutException("read timed out"))),
                        ChatFailure.TIMEOUT),
                Arguments.of("our own timeout", new ChatTimeoutException(), ChatFailure.TIMEOUT),
                Arguments.of("java.util.concurrent timeout", wrapped(new TimeoutException("t")), ChatFailure.TIMEOUT),
                Arguments.of("empty reply", new EmptyReplyException(), ChatFailure.EMPTY_REPLY),
                Arguments.of("deeply nested 429",
                        wrapped(wrapped(wrapped(new ClientException(429, "RESOURCE_EXHAUSTED", "q")))),
                        ChatFailure.RATE_LIMITED),
                Arguments.of("unknown exception", new IllegalStateException("surprise"), ChatFailure.INTERNAL));
    }

    @ParameterizedTest(name = "{0} -> {2}")
    @MethodSource("cases")
    void mapsToTheExpectedFailure(String label, Throwable thrown, ChatFailure expected) {
        assertThat(ChatFailureClassifier.classify(thrown)).isEqualTo(expected);
    }

    @org.junit.jupiter.api.Test
    void aCircularCauseChainDoesNotLoopForever() {
        RuntimeException a = new RuntimeException("a");
        RuntimeException b = new RuntimeException("b", a);
        a.initCause(b);

        assertThat(ChatFailureClassifier.classify(a)).isEqualTo(ChatFailure.INTERNAL);
    }
}
