package com.automation.core.global.exception;
import org.springframework.security.access.AccessDeniedException;
import com.automation.core.global.dto.response.AppResponse;
import org.springframework.boot.context.config.ConfigDataResourceNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Object> handleResourceNotFound(ResourceNotFoundException ex, WebRequest request) {
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now());
        body.put("status", HttpStatus.NOT_FOUND.value());
        body.put("error", "Resource Not Found");
        body.put("message", ex.getMessage());
        body.put("path", request.getDescription(false).replace("uri=", ""));
        return new ResponseEntity<>(body, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<AppResponse<Void>> handleApiException(ApiException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(AppResponse.error(ex.getStatus().value(), ex.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<AppResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(AppResponse.error(HttpStatus.FORBIDDEN.value(), ex.getMessage()));
    }

    /** An unknown URL: a 404, not "Something went wrong". */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<AppResponse<Void>> handleUnknownPath(NoResourceFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(AppResponse.error(HttpStatus.NOT_FOUND.value(), "No endpoint " + ex.getHttpMethod() + " /" + ex.getResourcePath()));
    }

    static final String BRANDING_FILE_TOO_LARGE = "The file is too large. Logos must be 1 MB or smaller and favicons 256 KB or smaller.";
    static final String FILE_TOO_LARGE = "The file is too large.";
    static final String VALUE_TOO_LARGE = "The file is too large to store.";

    /**
     * An upload over spring.servlet.multipart.max-file-size, refused before any controller sees it. The limits
     * named in the branding message apply only to the logo and favicon, so other uploads get a plain one.
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<AppResponse<Void>> handleTooLarge(MaxUploadSizeExceededException ex, WebRequest request) {
        String path = request.getDescription(false).replace("uri=", "");
        boolean branding = path.endsWith("/api/settings/branding/logo") || path.endsWith("/api/settings/branding/favicon");
        return ResponseEntity.badRequest()
                .body(AppResponse.error(HttpStatus.BAD_REQUEST.value(), branding ? BRANDING_FILE_TOO_LARGE : FILE_TOO_LARGE));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleGeneralException(Exception ex, WebRequest request) {
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now());
        body.put("status", HttpStatus.INTERNAL_SERVER_ERROR.value());
        body.put("error", "Something went wrong");
        body.put("message", ex.getMessage());
        body.put("path", request.getDescription(false).replace("uri=", ""));
        return new ResponseEntity<>(body, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    /**
     * A database constraint refused the change: a 409 with a plain message, never the SQL. A value too long for its
     * column (SQLState 22001, such as an image larger than its blob column) is the client's input, so a 400.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<AppResponse<Void>> handleConstraintViolation(DataIntegrityViolationException ex) {
        log.warn("Database constraint refused a change: {}", ex.getMostSpecificCause().getMessage());
        if (isDataTooLong(ex)) {
            return ResponseEntity.badRequest().body(AppResponse.error(HttpStatus.BAD_REQUEST.value(), VALUE_TOO_LARGE));
        }
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(AppResponse.error(HttpStatus.CONFLICT.value(), "This change conflicts with existing data. Refresh and try again."));
    }

    private static boolean isDataTooLong(Throwable ex) {
        for (Throwable cause = ex; cause != null && cause.getCause() != cause; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && "22001".equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<AppResponse<Void>> handleDuplicate(DuplicateResourceException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(AppResponse.error(HttpStatus.CONFLICT.value(), ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<AppResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return ResponseEntity.badRequest().body(AppResponse.error(HttpStatus.BAD_REQUEST.value(), message));
    }

}
