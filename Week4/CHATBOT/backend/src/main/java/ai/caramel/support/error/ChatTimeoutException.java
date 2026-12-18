package ai.caramel.support.error;

/** The model did not answer within {@code caramel.chat.request-timeout}. Mapped to {@link ChatFailure#TIMEOUT}. */
public class ChatTimeoutException extends RuntimeException {

    public ChatTimeoutException() {
        super("The model did not answer in time");
    }
}
