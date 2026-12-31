package com.automation.core.lands.model;

import com.automation.util.enums.Status;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.annotations.ApiParam;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "statutory_allocation_applications")
public class StatutoryAllocationApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDate applicationDate;

    private String applicationNo;

    private String luacNo;

    private String title; // Mr, Mrs, Alhaji, etc.

    private String titleOther;

    private String nationality;

    private String nationalityOther;

    private String placeOfBirth;

    private String stateOfOrigin;

    private LocalDate dateOfBirth;

    private String gender;

    private Status status;

    private String maritalStatus;

    private String occupation;

    private String occupationOther;

    private String homeAddress;

    private String townOrArea;

    private String lga;

    private String phoneNumber;

    private String email;

    private Boolean ownsStateLand;

    private String existingTitleNo;

    private String existingLandLocation;

    private Boolean isLandDeveloped;

    private Boolean isAssignorOrAssignee;

    private String assignedTitleNo;

    private String assignedLandLocation;

    private LocalDate assignedDate;

    private String assigneeNameAndAddress;

    private Boolean assignedLandDeveloped;

    private String plotType; // Residential, Commercial, etc.

    private String plotTypeDetail; // Hotel, School, etc.

    private String residentialBuildingType; // Block of flats, etc.

    private String plotSize;


    private String plotSizeOther;

    private String applicationFeeType;

    private BigDecimal applicationFeeAmount;

    private String otherFeesBreakdown;

    private BigDecimal proposedInvestment;

    private String investmentFinancing;

    private Boolean previousGovtAcquisition;

    private String previousAcquisitionLocation;

    private String previousAcquisitionSize;

    private LocalDate previousAcquisitionDate;

    private String acquiringAuthority;

    private String compensationStatus;

    private String compensationPartPayment;

    private Boolean isPayed;
    private LocalDateTime createdAt;

    // LONGTEXT in MySQL, text in PostgreSQL
    @Column(length = org.hibernate.Length.LONG32)
    private String swornDeclaration;

    private String applicantSignature;

    private LocalDate declarationDate;

    private Boolean illiterateJuratAttached;

    // Attachments (these should be saved separately or as paths/filenames)
    private String passportPhotos;
    private String taxClearances;
    private String declarationOfAge;
    private String administrativeCharges;
    private String feeReceipt;
    private String naturalizationDoc;
    private String oathDeclaration;


    // Corporate section (optional)
    private String incorporationCertificatePath;
    private String memorandumArticlesPath;
    private String directorPhotoPath;
    private String corpTaxClearance1Path;
    private String corpTaxClearance2Path;
    private String corpTaxClearance3Path;

    // Incorporated Trustees (optional)
    private String regDoc1Path;
    private String regDoc2Path;
    private String regDoc3Path;
    private String otherDoc1Path;
    private String otherDoc2Path;
    private String otherDoc3Path;
    private String otherDoc4Path;
    private String firstName;
    private String lastName;

    // GPS info
    private Double latitude;
    private Double longitude;
    private Double altitude;
    private Double gpsAccuracy;

    @Builder.Default
    @JsonIgnore
    @ApiParam(value = "Page number. This is to support multi paged response", example = "1")
    private Integer page = 1;

    @ApiParam(value = "Page size of returned records. Number of records to be returned on a page.", example = "10")
    @JsonIgnore
    @Builder.Default
    private Integer size = 25;

    @PrePersist
    public void prePersist() {
        createdAt = LocalDateTime.now();
    }

    // Getters & Setters (Can use Lombok to reduce boilerplate)

    // Constructors, toString(), equals(), hashCode() as needed
}

