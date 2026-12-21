package com.automation.core.demandnotice.dto.request;

import com.automation.core.demandnotice.enums.ServiceMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Records how and when the notice reached the payer. servedTo: who received it and in what capacity (for example
 * "Chika Eze, manager"). servedBy defaults to the signed-in officer. proof: postal tracking number, courier waybill,
 * photo or acknowledgement reference.
 */
public record ServiceRequest(
        @NotNull(message = "method is required") ServiceMethod method,
        @NotNull(message = "servedAt is required") LocalDateTime servedAt,
        @NotBlank(message = "Say who received the notice")
        @Size(max = 255, message = "servedTo must be at most 255 characters") String servedTo,
        @Size(max = 255, message = "servedBy must be at most 255 characters") String servedBy,
        @Size(max = 500, message = "proof must be at most 500 characters") String proof) {
}
