package com.automation.core.commerce.dto.request;

import com.automation.core.declaration.dto.request.DeclarationRequest;
import com.automation.core.commerce.model.BusinessType;
import com.automation.util.enums.Status;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class BusinessRegistrationRequest implements DeclarationRequest {
    private String businessName;
    private String ownerName;
    private String address;
    private String phone;
    private String email;
    private Status status;
    private LocalDate dateRegistered;
    private boolean isRenewal;
    private String comment;
    private String businessNumber;
    private Boolean isPayed;
    /** Required for a new registration: from GET /local-governments. */
    private String localGovernmentId;
    /** Required: from GET /wards/local-governments/{lgaId}/wards, and must be in that LGA. */
    private String wardId;
    /** Required: an active category from GET /business/categories. */
    private Long businessTypeId;

    /** Required: what the applicant is applying for and why (20 to 2000 characters). */
    private String description;

    /** Required, must be true: the applicant accepts the declaration and indemnity (GET /api/declaration). */
    private Boolean declarationAccepted;
}
