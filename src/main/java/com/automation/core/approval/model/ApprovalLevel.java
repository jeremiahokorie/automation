package com.automation.core.approval.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** One level of the chain a global admin set for a service. The service is stored as its ServiceType name. */
@Entity
@Table(name = "approval_level", uniqueConstraints = @UniqueConstraint(columnNames = {"service_type", "level_no"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalLevel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "service_type", nullable = false, length = 60)
    private String serviceType;

    @Column(name = "level_no", nullable = false)
    private Integer levelNo;

    @Column(nullable = false, length = 100)
    private String name;

    /** The Role.value whose holders act at this level. */
    @Column(name = "role_value", nullable = false)
    private String roleValue;

    private String updatedBy;
    private LocalDateTime updatedAt;
}
