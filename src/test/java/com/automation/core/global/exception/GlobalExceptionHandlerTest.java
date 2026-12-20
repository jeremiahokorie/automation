package com.automation.core.global.exception;

import com.automation.core.global.dto.response.AppResponse;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;

import static org.junit.jupiter.api.Assertions.*;

class GlobalExceptionHandlerTest {

    @Test
    void constraintErrorsAreA409WithoutSql() {
        DataIntegrityViolationException error = new DataIntegrityViolationException(
                "could not execute statement [insert into user_roles (users_id,roles_id) values (?,?)]",
                new SQLIntegrityConstraintViolationException("Duplicate entry '16-5' for key 'user_roles.uk_user_roles_user_role'"));

        ResponseEntity<AppResponse<Void>> response = new GlobalExceptionHandler().handleConstraintViolation(error);

        assertEquals(409, response.getStatusCode().value());
        assertEquals("This change conflicts with existing data. Refresh and try again.", response.getBody().getMessage());
        assertFalse(response.getBody().getMessage().contains("user_roles"));
    }

    @Test
    void valueTooLongForItsColumnIsA400() {
        // As MySQL reports an image too large for its blob column, wrapped by Hibernate and Spring
        DataIntegrityViolationException error = new DataIntegrityViolationException(
                "could not execute statement [insert into branding_asset ...]",
                new org.hibernate.exception.DataException("could not execute statement",
                        new SQLException("Data truncation: Data too long for column 'content' at row 1", "22001")));

        ResponseEntity<AppResponse<Void>> response = new GlobalExceptionHandler().handleConstraintViolation(error);

        assertEquals(400, response.getStatusCode().value());
        assertEquals(400, response.getBody().getStatus());
        assertEquals("The file is too large to store.", response.getBody().getMessage());
    }

    @Test
    void otherConstraintErrorsStayA409() {
        DataIntegrityViolationException error = new DataIntegrityViolationException("insert failed",
                new SQLException("Column 'content' cannot be null", "23000"));

        assertEquals(409, new GlobalExceptionHandler().handleConstraintViolation(error).getStatusCode().value());
    }

    @Test
    void uploadOverTheServerLimitIsA400() {
        ResponseEntity<AppResponse<Void>> response = new GlobalExceptionHandler().handleTooLarge(
                new MaxUploadSizeExceededException(1024 * 1024), request("/api/settings/branding/logo"));

        assertEquals(400, response.getStatusCode().value());
        assertEquals("The file is too large. Logos must be 1 MB or smaller and favicons 256 KB or smaller.",
                response.getBody().getMessage());
        assertEquals(response.getBody().getMessage(), new GlobalExceptionHandler().handleTooLarge(
                new MaxUploadSizeExceededException(1024 * 1024), request("/api/settings/branding/favicon")).getBody().getMessage());

        // Other uploads (land documents) are not told about logos
        ResponseEntity<AppResponse<Void>> other = new GlobalExceptionHandler().handleTooLarge(
                new MaxUploadSizeExceededException(1024 * 1024), request("/api/land/upload"));
        assertEquals(400, other.getStatusCode().value());
        assertEquals("The file is too large.", other.getBody().getMessage());
    }

    private static ServletWebRequest request(String path) {
        return new ServletWebRequest(new MockHttpServletRequest("POST", path));
    }
}
