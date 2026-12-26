package com.automation.core.lands.dto.response;

import com.automation.core.lands.model.StatutoryAllocation;
import com.automation.util.enums.Status;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class StatutoryAllocationResponse {
    private Long id;
    private String applicantName;
    private String passportPhotos;
    private String taxClearances;
    private String declarationOfAge;
    private String administrativeCharges;
    private String processingFees;
    private Status status;
    private String applicantEmail;
    private LocalDateTime createdAt = LocalDateTime.now();

    /** What the applicant said they are applying for; null on records that predate it. */
    private String description;
}
