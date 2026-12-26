package com.automation.core.transport.dto.request;

import com.automation.core.declaration.dto.request.DeclarationRequest;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Renewing a licence: the "data" part of POST /api/transport/vehicle-licence/{id}/renew. Route, motor park and
 * union replace the stored ones when given; blank keeps them.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VehicleLicenceRenewalRequest implements DeclarationRequest {

    private String route;
    private String motorPark;
    private String unionName;

    /** Required: what the applicant is applying for and why (20 to 2000 characters). */
    private String description;

    /** Required, must be true: the applicant accepts the declaration and indemnity (GET /api/declaration). */
    private Boolean declarationAccepted;
}
