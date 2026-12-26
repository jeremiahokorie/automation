package com.automation.core.health.dto.request;

import com.automation.core.declaration.dto.request.DeclarationRequest;
import lombok.Data;

@Data
public class ResearchEthicalApprovalRequest implements DeclarationRequest {
    private String projectTitle;
    private String principalInvestigator;
    private String institution;

    /** Optional, where the research takes place: from GET /local-governments. If given, wardId is required too. */
    private String localGovernmentId;

    /** From GET /wards/local-governments/{localGovernmentId}/wards. */
    private String wardId;

    /** Required: what the applicant is applying for and why (20 to 2000 characters). */
    private String description;

    /** Required, must be true: the applicant accepts the declaration and indemnity (GET /api/declaration). */
    private Boolean declarationAccepted;
}
