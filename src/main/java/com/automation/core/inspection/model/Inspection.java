package com.automation.core.inspection.model;


import com.automation.core.transport.model.CommercialVehicleLicence;
import com.automation.core.declaration.model.IndemnityDeclaration;
import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;
import com.automation.core.health.model.ResearchEthicalApproval;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.education.model.LessonCentre;
import com.automation.core.education.model.SchoolRegistration;
import com.automation.core.health.model.HealthFacility;
import com.automation.core.lands.model.CustomaryAllocationApplication;
import com.automation.core.lands.model.StatutoryAllocationApplication;
import com.automation.util.enums.Status;
import io.swagger.annotations.ApiParam;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;
import java.util.UUID;

@SuperBuilder
@Data
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "inspection")
public class Inspection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private UUID requestId;
    private String sourceService;
    private String applicantName;
    private String applicationType;
    private Status status;

    private String assignedTo;
    private String notes;

    /** What the applicant said they are applying for, on the current submission (renewals replace it). */
    @Column(name = "application_description", length = IndemnityDeclaration.MAX_DESCRIPTION_LENGTH)
    private String description;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** When the application reached its current stage: opened, paid or its last status change. Null on older records. */
    private LocalDateTime stageEnteredAt;

    /** How many approval levels this submission goes through; null when a single officer review applies. */
    private Integer approvalTotalLevels;
    /** The level waiting for a decision, its name and its role; all null once the chain has ended. */
    private Integer approvalCurrentLevel;
    private String approvalCurrentLevelName;
    private String approvalCurrentRole;

    /** Set when a global admin decided the application by override; null otherwise. */
    private LocalDateTime overriddenAt;
    /** Display name of the global admin who overrode. */
    private String overriddenBy;
    @Column(length = 500)
    private String overrideReason;

    /** Officers cannot process an UNPAID application. Null on records created before online payment existed. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 20)
    private PaymentStatus paymentStatus;

    @Column(unique = true)
    private String trackingReference;

    @PrePersist
    public void prePersist() {
        createdAt = LocalDateTime.now();
    }

    // Direct relationship with BusinessRegistration
    @OneToOne
    @JoinColumn(name = "business_registration_id")
    private BusinessRegistration businessRegistration;

//    @OneToOne
//    @JoinColumn(name = "health_facility_id")
//    private HealthFacility healthFacility;
//
//    @OneToOne
//    @JoinColumn(name = "school_registration_id")
//    private SchoolRegistration schoolRegistration;

    @OneToOne
    @JoinColumn(name = "health_facility_registration_id")
    private HealthFacility healthFacilityRegistration;

    @OneToOne
    @JoinColumn(name = "school_registration_id")
    private SchoolRegistration schoolRegistration;

    @OneToOne
    @JoinColumn(name = "lesson_centre_registration_id")
    private LessonCentre lessonCentreRegistration;

    @OneToOne
    @JoinColumn(name = "research_ethical_approval_id")
    private ResearchEthicalApproval researchEthicalApproval;

    @OneToOne
    @JoinColumn(name = "statutory_allocation_applications_id")
    private StatutoryAllocationApplication statutoryAllocationApplication;

    @OneToOne
    @JoinColumn(name = "customary_allocation_applications_id")
    private CustomaryAllocationApplication customaryAllocationApplication;

    @OneToOne
    @JoinColumn(name = "commercial_vehicle_licence_id")
    private CommercialVehicleLicence commercialVehicleLicence;

    @OneToOne()
    @JoinColumn(name = "environment_id")
    @ApiParam()
    private EnvironmentApplication environment;


}
