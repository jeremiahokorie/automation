package com.automation.core.lands.model;

import com.automation.core.global.model.User;
import com.automation.util.enums.Status;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@SuperBuilder
@Data
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "customary_allocation_applications")
public class CustomaryAllocationApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDate applicationDate;

    private String firstName;

    private String lastName;

    private String applicantTitle;

    private String nationality;

    private String placeOfBirth;

    private String stateOfOrigin;

    private LocalDate dateOfBirth;

    private String gender;
    private Status status;

    private String maritalStatus;

    private String occupation;

    private String homeAddress;

    private String townOrArea;

    private String lga;

    private String phoneNumber;

    private String email;

    private Boolean ownsCustomaryLand;

    private String existingLandLocation;

    private String landPurpose; // Residential, Commercial, etc.

    private String purposeDetail; // Hostel, School, etc.

    private String proposedBuildingType;

    private String plotSize;

    private String plotSizeOther;

    private BigDecimal applicationFeeAmount;

    private BigDecimal proposedDevelopmentCost;

    private String developmentFinancingPlan;

    private Boolean communityConsent;

    private LocalDate communityConsentDate;

    private String communityLeaderName;

    private String communityLeaderTitle;

    private String signatureOrMark;
    private LocalDate declarationDate;
    private LocalDateTime createdAt;
    private Boolean isPayed;

    // Attachments
    private String passportPhoto;
    private String taxClearance;
    private String affidavit;
    private String communityConsentLetter;
    private String developmentSketch;


    // GPS (if collected)
    private Double latitude;
    private Double longitude;
    private Double altitude;
    private Double gpsAccuracy;


    @PrePersist
    public void prePersist() {
        createdAt = LocalDateTime.now();
    }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User createdBy;
    // Getters and Setters (or use Lombok)
}

