package com.automation.core.tracking.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import com.automation.core.tracking.enums.ApplicationStatus;
import com.automation.core.payment.enums.PaymentStatus;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.Query;
import com.automation.core.tracking.model.ApplicationTracking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ApplicationTrackingRepository extends JpaRepository<ApplicationTracking, Long>, JpaSpecificationExecutor<ApplicationTracking> {
    Optional<ApplicationTracking> findByTrackingReference(String trackingReference);
    Optional<ApplicationTracking> findFirstByServiceIdAndApplicationIdOrderByCreatedAtDesc(String serviceId, Long applicationId);

    /** The newest permit for an application, counting renewals (which share the application ID). */
    Optional<ApplicationTracking> findFirstByServiceIdInAndApplicationIdAndCurrentStatusOrderByCreatedAtDesc(
            java.util.Collection<String> serviceIds, Long applicationId, ApplicationStatus currentStatus);

    /** Columns match ApplicationsReportProvider. A null filter is ignored. */
    @Query(value = """
            SELECT t.trackingReference, t.serviceId, COALESCE(i.applicantName, CONCAT(u.firstName, ' ', u.lastName)), u.email,
                   t.currentStatus, t.paymentStatus,
                   (SELECT SUM(p.amount) FROM Payment p WHERE p.trackingReference = t.trackingReference AND p.status = SUCCESS),
                   t.createdAt, t.updatedAt
            FROM ApplicationTracking t JOIN t.user u
            LEFT JOIN Inspection i ON i.trackingReference = t.trackingReference
            WHERE (:ownerId IS NULL OR u.id = :ownerId)
              AND (:serviceId IS NULL OR t.serviceId = :serviceId)
              AND (:status IS NULL OR t.currentStatus = :status)
              AND (:paymentStatus IS NULL OR t.paymentStatus = :paymentStatus)
              AND (CAST(:start AS LocalDateTime) IS NULL OR t.createdAt >= :start)
              AND (CAST(:end AS LocalDateTime) IS NULL OR t.createdAt < :end)
            ORDER BY t.id DESC
            """, countQuery = """
            SELECT COUNT(t) FROM ApplicationTracking t
            WHERE (:ownerId IS NULL OR t.user.id = :ownerId)
              AND (:serviceId IS NULL OR t.serviceId = :serviceId)
              AND (:status IS NULL OR t.currentStatus = :status)
              AND (:paymentStatus IS NULL OR t.paymentStatus = :paymentStatus)
              AND (CAST(:start AS LocalDateTime) IS NULL OR t.createdAt >= :start)
              AND (CAST(:end AS LocalDateTime) IS NULL OR t.createdAt < :end)
            """)
    Page<Object[]> findReportRows(Long ownerId, String serviceId, ApplicationStatus status, PaymentStatus paymentStatus,
                                  LocalDateTime start, LocalDateTime end, Pageable pageable);
}
