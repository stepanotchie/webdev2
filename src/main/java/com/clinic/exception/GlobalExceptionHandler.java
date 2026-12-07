package com.clinic.exception;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.clinic.security.ApiRequestIdFilter;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // 400 - @Valid failed: every failing field is reported in one response
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        List<ErrorResponse.FieldError> fieldErrors = ex.getBindingResult()
                .getFieldErrors().stream()
                .map(e -> new ErrorResponse.FieldError(e.getField(), e.getDefaultMessage()))
                .toList();
        logCategory("VALIDATION", HttpStatus.BAD_REQUEST, "fieldCount=" + fieldErrors.size());
        return build(HttpStatus.BAD_REQUEST, "Validation failed", fieldErrors);
    }

    // 404 - thrown by the service layer
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(ResourceNotFoundException ex) {
        logCategory("NOT_FOUND", HttpStatus.NOT_FOUND, "missing resource");
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), null);
    }

    // 409 - duplicate microchip number / duplicate username
    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ErrorResponse> handleDuplicate(DuplicateResourceException ex) {
        logCategory("DUPLICATE_CONFLICT", HttpStatus.CONFLICT, "unique rule rejected duplicate");
        return build(HttpStatus.CONFLICT, ex.getMessage(), null);
    }

    // 409 - Week 14: the data's current state blocks the action (delete of a referenced parent, no stock left)
    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ErrorResponse> handleConflict(ConflictException ex) {
        logCategory("STATE_CONFLICT", HttpStatus.CONFLICT, "business state conflict");
        return build(HttpStatus.CONFLICT, ex.getMessage(), null);
    }

    // 409 - Week 14: safety net. The database constraint (UNIQUE / FOREIGN KEY / CHECK) said no, e.g. when two
    // requests race each other. The SQL detail goes to the log only; the client gets a safe message.
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleIntegrity(DataIntegrityViolationException ex) {
        log.warn("category=DATA_INTEGRITY op=\"{}\" cause=\"{}\"",
                MDC.get(ApiRequestIdFilter.MDC_OPERATION), ex.getMostSpecificCause().getClass().getSimpleName());
        return build(HttpStatus.CONFLICT,
                "The request conflicts with existing data (a database constraint rejected it)", null);
    }

    // 400 - unknown owner, invalid sort field/direction, trimmed length violation
    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ErrorResponse> handleInvalidRequest(InvalidRequestException ex) {
        logCategory("INVALID_REQUEST", HttpStatus.BAD_REQUEST, "invalid business parameter");
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), null);
    }

    // 400 - malformed JSON or wrong type in the body
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        logCategory("MALFORMED_BODY", HttpStatus.BAD_REQUEST, "unreadable JSON");
        return build(HttpStatus.BAD_REQUEST, "Malformed or unreadable request body", null);
    }

    // 400 - wrong type in the URL (e.g. /api/pets/abc or ?size=abc)
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        logCategory("TYPE_MISMATCH", HttpStatus.BAD_REQUEST, "param=" + ex.getName());
        return build(HttpStatus.BAD_REQUEST, "Invalid value for parameter '" + ex.getName() + "'", null);
    }

    // 405 - e.g. POST /api/pets/1
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        logCategory("METHOD_NOT_ALLOWED", HttpStatus.METHOD_NOT_ALLOWED, ex.getMethod());
        return build(HttpStatus.METHOD_NOT_ALLOWED, "HTTP method not supported for this endpoint", null);
    }

    // 404 - unknown URL
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResource(NoResourceFoundException ex) {
        logCategory("NO_RESOURCE", HttpStatus.NOT_FOUND, "unknown route");
        return build(HttpStatus.NOT_FOUND, "Resource not found", null);
    }

    // 403 - Week 15: a @PreAuthorize check in the service layer said no. Without this handler the catch-all below
    // would turn it into a misleading 500. (URL-level denials never reach here: the security filter answers first.)
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex) {
        logCategory("METHOD_ACCESS_DENIED", HttpStatus.FORBIDDEN, "service authorization denied");
        return build(HttpStatus.FORBIDDEN, "You do not have permission to do this.", null);
    }

    // 401 - Week 15: authentication was required but missing (same reason as above)
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthentication(AuthenticationException ex) {
        logCategory("UNAUTHENTICATED", HttpStatus.UNAUTHORIZED, "authentication required");
        return build(HttpStatus.UNAUTHORIZED, "Authentication required. Please sign in.", null);
    }

    // 500 - generic fallback: details (and the stack trace) go to the log, the client gets a safe message
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(Exception ex) {
        log.error("category=INTERNAL_ERROR op=\"{}\" exception={}",
                MDC.get(ApiRequestIdFilter.MDC_OPERATION), ex.getClass().getSimpleName(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred", null);
    }

    private void logCategory(String category, HttpStatus status, String detail) {
        log.warn("category={} status={} op=\"{}\" detail=\"{}\"",
                category, status.value(), MDC.get(ApiRequestIdFilter.MDC_OPERATION), detail);
    }

    private ResponseEntity<ErrorResponse> build(HttpStatus status, String message,
            List<ErrorResponse.FieldError> errors) {
        ErrorResponse body = new ErrorResponse(status.value(), message, System.currentTimeMillis(), errors);
        return ResponseEntity.status(status).body(body);
    }
}
