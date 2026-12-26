package com.automation.core.transport.dto.request;

import com.automation.core.declaration.dto.request.DeclarationRequest;
import com.automation.core.transport.enums.VehicleCategory;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A new commercial vehicle licence: the "data" part of POST /api/transport/vehicle-licence/apply. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VehicleLicenceRequest implements DeclarationRequest {

    // Owner (required unless marked optional)
    private String ownerName;
    private String ownerPhone;
    /** Optional: emails go to the account's address when it is blank. */
    private String ownerEmail;
    private String ownerAddress;
    /** Where the vehicle is based; the ward must be in the local government (GET /local-governments, GET /wards/local-governments/{lgaId}/wards). */
    private String localGovernmentId;
    private String wardId;

    // Vehicle (required unless marked optional)
    private VehicleCategory vehicleCategory;
    private String plateNumber;
    private String chassisNumber;
    private String engineNumber;
    private String make;
    private String model;
    private Integer yearOfManufacture;
    /** Optional. */
    private String colour;
    /** Optional; passengers, not counting the driver. */
    private Integer seatingCapacity;

    // Operation (optional)
    private String route;
    private String motorPark;
    private String unionName;

    /** Required: what the applicant is applying for and why (20 to 2000 characters). */
    private String description;

    /** Required, must be true: the applicant accepts the declaration and indemnity (GET /api/declaration). */
    private Boolean declarationAccepted;
}
