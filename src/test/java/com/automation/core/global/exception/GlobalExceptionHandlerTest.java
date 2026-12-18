package com.automation.core.global.exception;

import com.automation.core.global.dto.response.AppResponse;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;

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
}
