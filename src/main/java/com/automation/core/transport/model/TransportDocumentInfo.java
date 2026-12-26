package com.automation.core.transport.model;

/** A stored transport document without its content. */
public record TransportDocumentInfo(String fieldName, String fileName, String contentType, long size) {
}
