package com.automation.core.settings.dto.request;

/** The title printed under the signature (required) and the signatory's name (blank clears it). */
public record UpdateSignatoryRequest(String title, String name) {
}
