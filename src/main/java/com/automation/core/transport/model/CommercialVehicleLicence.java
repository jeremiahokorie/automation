package com.automation.core.transport.model;

import com.automation.core.global.model.User;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;
import com.automation.core.transport.enums.VehicleCategory;
import com.automation.util.enums.Status;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A Ministry of Transportation licence for a vehicle that carries passengers or goods for hire. One record per vehicle:
 * a renewal reopens it (and its inspection) and gets a new tracking record, as the environment permit does.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "commercial_vehicle_licence",
        uniqueConstraints = @UniqueConstraint(name = "uk_vehicle_licence_plate", columnNames = "plate_number"))
public class CommercialVehicleLicence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** MOT-CVL-000123: set on first approval and kept on every renewal. */
    @Column(name = "licence_number", unique = true, length = 30)
    private String licenceNumber;

    // Owner
    @Column(name = "owner_name", nullable = false)
    private String ownerName;
    @Column(name = "owner_phone", nullable = false, length = 30)
    private String ownerPhone;
    @Column(name = "owner_email")
    private String ownerEmail;
    @Column(name = "owner_address", nullable = false, length = 500)
    private String ownerAddress;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "local_government_id")
    private LocalGovernment localGovernment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ward_id")
    private Ward ward;

    // Vehicle
    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_category", nullable = false, length = 20)
    private VehicleCategory vehicleCategory;
    /** Upper case without spaces, so the same plate cannot be licensed twice. */
    @Column(name = "plate_number", nullable = false, length = 20)
    private String plateNumber;
    @Column(name = "chassis_number", nullable = false, length = 50)
    private String chassisNumber;
    @Column(name = "engine_number", nullable = false, length = 50)
    private String engineNumber;
    @Column(nullable = false, length = 100)
    private String make;
    @Column(nullable = false, length = 100)
    private String model;
    @Column(name = "year_of_manufacture", nullable = false)
    private Integer yearOfManufacture;
    @Column(length = 50)
    private String colour;
    @Column(name = "seating_capacity")
    private Integer seatingCapacity;

    // Operation
    @Column(length = 255)
    private String route;
    @Column(name = "motor_park", length = 255)
    private String motorPark;
    @Column(name = "union_name", length = 255)
    private String unionName;

    // Metadata
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Status status;
    private Boolean isPayed;
    @Column(length = 1000)
    private String comment;
    private LocalDate applicationDate;
    private LocalDate approvalDate;
    private LocalDate rejectionDate;
    private String permitUrl;
    private LocalDateTime permitGeneratedDate;
    /** When the licence runs out; null until first approved. */
    @Column(name = "expires_at")
    private LocalDateTime expiresAt;
    @Column(name = "renewed_at")
    private LocalDateTime renewedAt;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User createdBy;

    @PrePersist
    void prePersist() {
        createdAt = LocalDateTime.now();
    }

    /** The licence number a record gets when it is first approved. */
    public static String licenceNumberFor(Long id) {
        return String.format("MOT-CVL-%06d", id);
    }
}
