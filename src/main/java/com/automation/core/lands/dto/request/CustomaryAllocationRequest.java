package com.automation.core.lands.dto.request;

import com.automation.core.declaration.dto.request.DeclarationRequest;
import com.automation.util.enums.Status;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class CustomaryAllocationRequest implements DeclarationRequest {
        private LocalDate applicationDate;
        @NotBlank
        private String firstName;
        @NotBlank
        private String lastName;
        private String applicantTitle;
        private String nationality;
        private String placeOfBirth;
        private String stateOfOrigin;
        private LocalDate dateOfBirth;
        private String gender;
        private String maritalStatus;
        private String occupation;
        private String homeAddress;
        private String townOrArea;
        private String lga;
        private String phoneNumber;
        private String email;
        private Boolean ownsCustomaryLand;
        private String existingLandLocation;
        private String landPurpose;
        private String purposeDetail;
        private String proposedBuildingType;
        private String plotSize;
        private String plotSizeOther;
        private String employerName;
        private String officeAddress;
        private BigDecimal applicationFeeAmount;
        private BigDecimal proposedDevelopmentCost;
        private String developmentFinancingPlan;
        private Boolean communityConsent;
        private LocalDate communityConsentDate;
        private String communityLeaderName;
        private String communityLeaderTitle;
        private String signatureOrMark;
        private LocalDate declarationDate;
        private String companyName;
        private String companyType;
        private String contactAddress;
        private String companyPhoneNumber;
        private String cacRegistrationNo;
        private LocalDate registrationDate;
        private String sourceOfCapital;
        private String managerName;
        private String ceoName;
        private String contactPerson;
        private String representativeName;
        private String representativeAddress;
        private String representativePhone;
        private String representativeEmail;
        private Status status;

        private String plotLocation;
        private String landAcquisitionMode;
        private String landUsePurpose;
        private String sheetNo;
        private String areaOfficeNo;
        private String areaSize;
        private Boolean isPayed;


        private String passportPhoto;
        private String taxClearance;
        private String affidavit;
        private String communityConsentLetter;
        private String developmentSketch;

    /** Required: what the applicant is applying for and why (20 to 2000 characters). */
    private String description;

    /** Required, must be true: the applicant accepts the declaration and indemnity (GET /api/declaration). */
    private Boolean declarationAccepted;
}
