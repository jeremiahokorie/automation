package com.automation.core.lands.model;

import com.automation.core.declaration.model.ApplicationDeclaration;
import com.automation.util.enums.Status;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "certificate_of_occupancy")
public class CertificateOfOccupancy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String applicantName;
    private String districtHeadLetter;
    private String salesAgreement;
    private String declarationOfAge;
    private String taxClearance;
    private String surveyData;
    @Enumerated(EnumType.STRING)
    private Status status;
    private String applicantEmail;
    private String localGovernmentConfirmationLetter;
    private LocalDateTime createdAt = LocalDateTime.now();
    private String comment;
    private LocalDate approvalDate;
    private LocalDate rejectionDate;
    private String certificateUrl;

    /** The applicant's description and acceptance of the declaration and indemnity. */
    @Embedded
    private ApplicationDeclaration declaration;
}
