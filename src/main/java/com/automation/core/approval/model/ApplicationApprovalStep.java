package com.automation.core.approval.model;

import com.automation.core.approval.enums.StepStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/** An application's own copy of a level, taken when it was paid, so later changes to the chain leave it alone. */
@Entity
@Table(name = "application_approval_step",
        uniqueConstraints = @UniqueConstraint(columnNames = {"inspection_id", "level_no"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApplicationApprovalStep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "inspection_id", nullable = false)
    private Long inspectionId;

    @Column(name = "level_no", nullable = false)
    private Integer levelNo;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "role_value", nullable = false)
    private String roleValue;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private StepStatus status;

    /** Lower case; null until someone acts. */
    private String actedByEmail;
    private String actedByName;

    @Column(length = 500)
    private String comment;

    private LocalDateTime activatedAt;
    private LocalDateTime actedAt;
}
