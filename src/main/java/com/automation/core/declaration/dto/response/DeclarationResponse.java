package com.automation.core.declaration.dto.response;

/** The declaration the application forms show, and the limits on the description. */
public record DeclarationResponse(String version, String title, String confirmationLabel, String text,
                                  int minDescriptionLength, int maxDescriptionLength) {
}
