package com.automation.core.commerce.dto.response;

import com.automation.core.permit.enums.PermitStatus;
import com.automation.core.payment.dto.response.ApplicationPaymentInfo;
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
public class BusinessRegistrationResponse {
    private Long id;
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
    private ApplicationPaymentInfo payment;
    private String localGovernmentId;
    private String localGovernmentName;
    private String wardId;
    private String wardName;
    private Long businessTypeId;
    private String businessTypeName;
    /** Filled by verification: ACTIVE, SUSPENDED or REVOKED, or null if no permit has been issued. */
    private PermitStatus permitStatus;
    /** Filled by verification: true only for an approved business whose permit is active. */
    private Boolean permitValid;

}
