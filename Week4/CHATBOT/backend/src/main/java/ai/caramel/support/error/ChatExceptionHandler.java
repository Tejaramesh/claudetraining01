package ai.caramel.support.error;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

/**
 * Turns every failure into a friendly {@code application/problem+json} response. The response text
 * comes from {@link ChatFailure} only. Logs carry the failure code and exception class name, never
 * the message, request text, provider body or any key.
 */
@RestControllerAdvice
public class ChatExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ChatExceptionHandler.class);

    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        HandlerMethodValidationException.class,
        ConstraintViolationException.class,
        HttpMessageNotReadableException.class
    })
    public ResponseEntity<ProblemDetail> invalidRequest(Exception ex) {
        return ChatFailure.INVALID_REQUEST.toResponse();
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> unexpected(Exception ex) {
        // Standard Spring web errors (404, 405, 415, ...) keep their client-error status.
        if (ex instanceof ErrorResponse errorResponse) {
            HttpStatusCode status = errorResponse.getStatusCode();
            if (status.is4xxClientError()) {
                ProblemDetail problem = ChatFailure.INVALID_REQUEST.toProblemDetail();
                problem.setStatus(status.value());
                return ResponseEntity.status(status)
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body(problem);
            }
        }
        ChatFailure failure = ChatFailureClassifier.classify(ex);
        // Failure code, exception class names and the numeric provider status only. Never the
        // message, request text, provider body or any key.
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        log.warn("Chat request failed: code={} exception={} root={} providerStatus={}",
                failure.code(), ex.getClass().getName(), root.getClass().getName(),
                ChatFailureClassifier.providerStatus(ex));
        return failure.toResponse();
    }
}
