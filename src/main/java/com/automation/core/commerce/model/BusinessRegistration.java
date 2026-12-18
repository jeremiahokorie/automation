package com.automation.core.commerce.model;

import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;

import com.automation.core.global.model.User;
import com.automation.util.enums.Status;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;

@SuperBuilder
@Data
@AllArgsConstructor
@NoArgsConstructor
@Entity
public class BusinessRegistration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String businessName;
    private String ownerName;
    private String address;
    private String phone;
    private String email;
//  @Enumerated(EnumType.STRING)
    private Status status;
    private LocalDate dateRegistered;
    private boolean isRenewal;
    private boolean isExpired;
    private String businessNumber;
    private String comment;
    private LocalDate renewalDate;
    private String permitUrl;
    private LocalDateTime permitGeneratedDate;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
    private String AuthorizationUrl;
    private Boolean isPayed;
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;
    @Column(name = "renewed_at")
    private LocalDateTime renewedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User createdBy;

    @PrePersist
    public void prePersist() {
        createdAt = LocalDateTime.now();
    }

    /** Where the business operates. The ward must belong to the LGA. Null on businesses registered before this existed. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "local_government_id")
    private LocalGovernment localGovernment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ward_id")
    private Ward ward;

    /** The business category. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "business_type_id")
    private BusinessType businessType;
}
