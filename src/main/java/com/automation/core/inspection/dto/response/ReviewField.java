package com.automation.core.inspection.dto.response;

/** One submitted field: its label on the form, and its value as text (null when empty). */
public record ReviewField(String label, String value) {
}
