package com.automation.core.basepa.dto.request;

import com.automation.core.declaration.dto.request.DeclarationRequest;
import com.automation.util.enums.PermitType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PermitRenewRequest implements DeclarationRequest {
    private String operationalLicenseNumber;
    private String email;
    private PermitType permitType;
    private String comment;

    /** Required: what the applicant is applying for and why (20 to 2000 characters). */
    private String description;

    /** Required, must be true: the applicant accepts the declaration and indemnity (GET /api/declaration). */
    private Boolean declarationAccepted;
}
