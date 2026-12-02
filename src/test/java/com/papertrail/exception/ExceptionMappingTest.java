package com.papertrail.exception;

import com.papertrail.dto.ApiResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the exception hierarchy + {@link GlobalExceptionHandler}.
 * Proves every domain error maps to the right HTTP status and the client
 * always sees {@code {"error": "..."}} — never a stack trace.
 * Pure unit tests: no Spring context, no database.
 */
class ExceptionMappingTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void validationMapsTo400() {
        ResponseEntity<ApiResponse<?>> res =
                handler.handlePaperTrail(new ValidationException("bad input"));
        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
        assertEquals("bad input", res.getBody().error());
    }

    @Test
    void notFoundMapsTo404() {
        ResponseEntity<ApiResponse<?>> res =
                handler.handlePaperTrail(new ResourceNotFoundException("gone"));
        assertEquals(HttpStatus.NOT_FOUND, res.getStatusCode());
    }

    @Test
    void conflictMapsTo409() {
        ResponseEntity<ApiResponse<?>> res =
                handler.handlePaperTrail(new ConflictException("taken"));
        assertEquals(HttpStatus.CONFLICT, res.getStatusCode());
    }

    @Test
    void duplicateDocumentMapsTo409() {
        ResponseEntity<ApiResponse<?>> res =
                handler.handlePaperTrail(new DuplicateDocumentException("duplicate"));
        assertEquals(HttpStatus.CONFLICT, res.getStatusCode());
    }

    @Test
    void accessDeniedMapsTo403() {
        ResponseEntity<ApiResponse<?>> res =
                handler.handlePaperTrail(new AccessDeniedException("nope"));
        assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
    }

    @Test
    void emailNotConfiguredMapsTo503() {
        ResponseEntity<ApiResponse<?>> res =
                handler.handlePaperTrail(new EmailNotConfiguredException("no key"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, res.getStatusCode());
    }

    @Test
    void unexpectedExceptionMapsToGeneric500() {
        ResponseEntity<ApiResponse<?>> res =
                handler.handleUnexpected(new IllegalStateException("boom"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
        assertFalse(res.getBody().error().contains("boom"),
                "internal detail must not leak to the client");
    }

    @Test
    void baseExceptionCarriesItsStatus() {
        PaperTrailException ex = new PaperTrailException("x", HttpStatus.BAD_GATEWAY);
        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatus());
    }
}
