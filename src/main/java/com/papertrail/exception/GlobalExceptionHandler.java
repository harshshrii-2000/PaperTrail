package com.papertrail.exception;

import com.papertrail.dto.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Translates the exception hierarchy into JSON error responses
 * (polymorphism: one handler per level of the hierarchy).
 *
 * <p>Every error the browser sees is {@code {"error": "<message>"}} with the
 * mapped HTTP status — stack traces never leak to the client.
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Domain errors: status + message come from the exception itself. */
    @ExceptionHandler(PaperTrailException.class)
    public ResponseEntity<ApiResponse<?>> handlePaperTrail(PaperTrailException ex) {
        return ResponseEntity.status(ex.getStatus()).body(ApiResponse.error(ex.getMessage()));
    }

    /** File bigger than spring.servlet.multipart.max-file-size → 413. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<?>> handleTooLarge(MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(413)
                .body(ApiResponse.error("File exceeds the 25 MB limit."));
    }

    /** Unknown static/API path → 404 (not a 500). */
    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<?>> handleNoResource(
            org.springframework.web.servlet.resource.NoResourceFoundException ex) {
        return ResponseEntity.status(404).body(ApiResponse.error("Not found."));
    }

    /** Last resort: 500 with a generic message; the real error goes to the log. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<?>> handleUnexpected(Exception ex) {
        log.error("[server] unexpected error", ex);
        return ResponseEntity.status(500)
                .body(ApiResponse.error("Something went wrong. The action has been logged."));
    }
}
