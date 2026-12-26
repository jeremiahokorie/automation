package com.automation.core.inspection.dto.response;

/**
 * A document field of the application. {@code id} is what GET /inspection/{id}/documents/{documentId} takes.
 * {@code available} is false when nothing was uploaded or the stored file cannot be found.
 */
public record ReviewDocument(String id, String label, String fileName, String contentType, Long size, boolean available) {

    public static ReviewDocument unavailable(String id, String label) {
        return new ReviewDocument(id, label, null, null, null, false);
    }
}
