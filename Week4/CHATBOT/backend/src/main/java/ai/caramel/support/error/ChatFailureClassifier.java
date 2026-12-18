package ai.caramel.support.error;

import com.google.genai.errors.ApiException;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeoutException;

/**
 * Maps whatever the provider call threw to one of our friendly {@link ChatFailure}s.
 *
 * <p>Spring AI wraps SDK failures in a plain {@code RuntimeException}, so the whole cause chain is
 * inspected. The SDK types were checked with javap on google-genai 1.65.0: {@link ApiException}
 * ({@code code()} is the HTTP status), its subclasses {@code ClientException} (4xx) and
 * {@code ServerException} (5xx), and {@code GenAiIOException} for network failures.
 */
public final class ChatFailureClassifier {

    private static final int MAX_DEPTH = 20;

    private ChatFailureClassifier() {
    }

    public static ChatFailure classify(Throwable thrown) {
        List<Throwable> chain = causeChain(thrown);

        // Most specific signals first, regardless of where in the chain they sit: an IO wrapper
        // around a socket timeout is a TIMEOUT, not merely "unavailable".
        if (any(chain, EmptyReplyException.class::isInstance)) {
            return ChatFailure.EMPTY_REPLY;
        }
        if (any(chain, ChatFailureClassifier::isTimeout)) {
            return ChatFailure.TIMEOUT;
        }
        for (Throwable t : chain) {
            if (t instanceof ApiException api) {
                return switch (api.code()) {
                    case 429 -> ChatFailure.RATE_LIMITED;
                    case 408, 504 -> ChatFailure.TIMEOUT;
                    // Other provider errors, including a bad key or unknown model, are our problem
                    // and not the customer's: the assistant is simply unavailable right now.
                    default -> ChatFailure.UNAVAILABLE;
                };
            }
        }
        if (any(chain, t -> t instanceof IOException || t.getClass().getName().equals("com.google.genai.errors.GenAiIOException"))) {
            return ChatFailure.UNAVAILABLE;
        }
        return ChatFailure.INTERNAL;
    }

    /** HTTP status of the provider error in the chain, or -1. Safe to log: it is a number only. */
    public static int providerStatus(Throwable thrown) {
        for (Throwable t : causeChain(thrown)) {
            if (t instanceof ApiException api) {
                return api.code();
            }
        }
        return -1;
    }

    private static boolean isTimeout(Throwable t) {
        return t instanceof ChatTimeoutException
                || t instanceof TimeoutException
                || t instanceof HttpTimeoutException
                || t instanceof java.net.SocketTimeoutException
                || t instanceof InterruptedIOException && t.getClass().getSimpleName().contains("Timeout");
    }

    private static boolean any(List<Throwable> chain, java.util.function.Predicate<Throwable> test) {
        return chain.stream().anyMatch(test);
    }

    /** The throwable and its causes, outermost first, guarding against cycles and absurd depth. */
    private static List<Throwable> causeChain(Throwable thrown) {
        List<Throwable> chain = new ArrayList<>();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = thrown;
        while (current != null && chain.size() < MAX_DEPTH && seen.add(current)) {
            chain.add(current);
            current = current.getCause();
        }
        return chain;
    }
}
