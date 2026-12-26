package com.automation.core.education.dto.request;

import com.automation.core.declaration.dto.request.DeclarationRequest;
import lombok.Data;

@Data
public class LessonCentreRegistrationRequest implements DeclarationRequest {
    private String centreName;
    private String subjectSpecialization;
    private String address;
    private String phone;
    private String email;
    private String ownerName;

    /** Required: from GET /local-governments. */
    private String localGovernmentId;

    /** Required: from GET /wards/local-governments/{localGovernmentId}/wards. */
    private String wardId;

    /** Required: what the applicant is applying for and why (20 to 2000 characters). */
    private String description;

    /** Required, must be true: the applicant accepts the declaration and indemnity (GET /api/declaration). */
    private Boolean declarationAccepted;
}
