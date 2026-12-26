package com.automation.core.inspection.service.review;

/** A document's bytes, ready to send. */
public record DocumentFile(String fileName, String contentType, byte[] content) {
}
