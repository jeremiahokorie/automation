package com.automation.core.health.dto.response;

import com.automation.core.payment.dto.response.ApplicationPaymentInfo;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class HealthRegistrationResponse {
    private Long id;
    private String facilityName;
    private String facilityType;
    private String address;
    private String phone;
    private String email;
    private String ownerName;
    private String status;
    private String permitUrl;
    /** Only set in the response to a new submission. */
    private ApplicationPaymentInfo payment;
    private LocalDateTime createdAt;
    /** Null on applications made before the location was collected. */
    private String localGovernmentId;
    private String localGovernmentName;
    private String wardId;
    private String wardName;
}

