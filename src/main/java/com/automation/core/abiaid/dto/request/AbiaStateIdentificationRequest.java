package com.automation.core.abiaid.dto.request;

import com.automation.core.declaration.dto.request.DeclarationRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

@Data
public class AbiaStateIdentificationRequest implements DeclarationRequest {
    @NotBlank
    private String address;

    @NotBlank
    private String lgaId;

    @NotBlank
    private String wardId;

    @NotNull
    private LocalDate dateOfBirth;

    @NotBlank
    private String nin;

    /** Required: what the applicant is applying for and why (20 to 2000 characters). */
    private String description;

    /** Required, must be true: the applicant accepts the declaration and indemnity (GET /api/declaration). */
    private Boolean declarationAccepted;
}
