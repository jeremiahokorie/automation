package com.automation.core.demandnotice.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** receivedOn: only when staff record a written objection; a payer's objection on the portal is received today. */
public record ObjectionRequest(
        @NotBlank(message = "State the grounds of the objection")
        @Size(min = 20, max = 2000, message = "The grounds must be between 20 and 2000 characters") String grounds,
        LocalDate receivedOn) {
}
