package ai.caramel.support.error;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

/**
 * Every failure the customer can see. The friendly {@code detail} text is fixed per code and is
 * never taken from an exception message, so provider payloads, stack traces and keys cannot leak.
 */
public enum ChatFailure {

    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "Invalid request",
            "Please type a question and try again. Very long messages need to be shortened."),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Too many requests",
            "The assistant is busy right now. Please wait a moment and try again."),
    UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Assistant unavailable",
            "The assistant cannot respond right now. Please try again shortly."),
    TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "Response took too long",
            "The assistant took too long to respond. Please try again."),
    EMPTY_REPLY(HttpStatus.BAD_GATEWAY, "No reply",
            "The assistant could not produce a reply. Please try again."),
    INTERNAL(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong",
            "Something went wrong on our side. Please try again.");

    private final HttpStatus status;
    private final String title;
    private final String detail;

    ChatFailure(HttpStatus status, String title, String detail) {
        this.status = status;
        this.title = title;
        this.detail = detail;
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }

    public String detail() {
        return detail;
    }

    public String code() {
        return name();
    }

    /** RFC 9457 problem details with the stable {@code code} property. */
    public ProblemDetail toProblemDetail() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setProperty("code", code());
        return problem;
    }

    public ResponseEntity<ProblemDetail> toResponse() {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(toProblemDetail());
    }
}
