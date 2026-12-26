package com.automation.core.declaration;

import com.automation.core.declaration.model.ApplicationDeclaration;
import com.automation.core.declaration.model.IndemnityDeclaration;
import com.automation.core.global.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.*;

class IndemnityDeclarationTest {

    @Test
    void acceptsATrimmedDescriptionAndRecordsTheVersion() {
        ApplicationDeclaration declaration = IndemnityDeclaration.accept("  Renewing my environmental permit for 2027  ", true);
        assertEquals("Renewing my environmental permit for 2027", declaration.getDescription());
        assertEquals(IndemnityDeclaration.VERSION, declaration.getVersion());
        assertNotNull(declaration.getAcceptedAt());
    }

    @Test
    void refusesAMissingShortOrLongDescription() {
        assertBadRequest("Describe what you are applying for", null, true);
        assertBadRequest("Describe what you are applying for", "   ", true);
        assertBadRequest("Describe what you are applying for in at least 20 characters", "A permit", true);
        assertBadRequest("The description must be 2000 characters or fewer", "x".repeat(2001), true);
    }

    @Test
    void refusesWithoutTheConfirmation() {
        assertBadRequest("Confirm the declaration and indemnity before you submit", "Registering a new pharmacy shop", null);
        assertBadRequest("Confirm the declaration and indemnity before you submit", "Registering a new pharmacy shop", false);
    }

    private static void assertBadRequest(String message, String description, Boolean accepted) {
        ApiException error = assertThrows(ApiException.class, () -> IndemnityDeclaration.accept(description, accepted));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        assertEquals(message, error.getMessage());
    }
}
