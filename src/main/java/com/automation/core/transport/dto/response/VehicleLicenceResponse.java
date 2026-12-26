package com.automation.core.transport.dto.response;

import com.automation.core.inspection.dto.response.ReviewDocument;
import com.automation.core.payment.dto.response.ApplicationPaymentInfo;
import com.automation.core.transport.enums.VehicleCategory;
import com.automation.util.enums.Status;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** A commercial vehicle licence. {@code payment} is only set on apply and renew. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class VehicleLicenceResponse {
    private Long id;
    private String licenceNumber;
    private String ownerName;
    private String ownerPhone;
    private String ownerEmail;
    private String ownerAddress;
    private String localGovernmentId;
    private String localGovernment;
    private String wardId;
    private String ward;
    private VehicleCategory vehicleCategory;
    private String plateNumber;
    private String chassisNumber;
    private String engineNumber;
    private String make;
    private String model;
    private Integer yearOfManufacture;
    private String colour;
    private Integer seatingCapacity;
    private String route;
    private String motorPark;
    private String unionName;
    private Status status;
    private Boolean isPayed;
    private String comment;
    private String description;
    private LocalDate applicationDate;
    private LocalDate approvalDate;
    private LocalDate rejectionDate;
    private LocalDateTime expiresAt;
    private LocalDateTime renewedAt;
    private LocalDateTime createdAt;
    /** True when approved and the expiry date has passed: the owner should renew. */
    private Boolean expired;
    /** Each document field and whether it was uploaded; open one at /{id}/documents/{documentId}. */
    private List<ReviewDocument> documents;
    private ApplicationPaymentInfo payment;
}
