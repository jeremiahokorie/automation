package com.automation.core.commerce.dto.response;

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
//    private BusinessType businessType;

}
