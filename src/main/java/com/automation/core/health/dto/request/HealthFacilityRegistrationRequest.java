package com.automation.core.health.dto.request;

import com.automation.core.declaration.dto.request.DeclarationRequest;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class HealthFacilityRegistrationRequest implements DeclarationRequest {
    @NotBlank(message = "Facility name is required")
    private String facilityName;

    @NotBlank(message = "Facility type is required")
    private String facilityType;

    @NotBlank(message = "Address is required")
    private String address;

    @NotBlank(message = "Phone number is required")
    private String phone;

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email format")
    private String email;

    @NotBlank(message = "Owner name is required")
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
