package com.automation.core.lands.model;

/** A stored land document without its content. */
public record LandDocumentInfo(String fieldName, String fileName, String contentType, long size) {
}
