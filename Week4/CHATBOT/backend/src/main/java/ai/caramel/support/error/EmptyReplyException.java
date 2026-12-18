package ai.caramel.support.error;

/** The model answered with nothing usable. Mapped to {@link ChatFailure#EMPTY_REPLY}. */
public class EmptyReplyException extends RuntimeException {

    public EmptyReplyException() {
        super("The model returned an empty reply");
    }
}
