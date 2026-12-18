package com.automation.core.health.dto.request;

import lombok.Data;

@Data
public class ResearchEthicalApprovalRequest {
    private String projectTitle;
    private String principalInvestigator;
    private String institution;

    /** Optional, where the research takes place: from GET /local-governments. If given, wardId is required too. */
    private String localGovernmentId;

    /** From GET /wards/local-governments/{localGovernmentId}/wards. */
    private String wardId;
}
