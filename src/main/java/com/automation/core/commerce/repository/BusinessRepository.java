package com.automation.core.commerce.repository;

import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.Query;
import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.commerce.model.BusinessType;
import com.automation.core.global.model.User;
import com.automation.util.enums.Status;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BusinessRepository extends JpaRepository<BusinessRegistration, Long> {
    BusinessRegistration findBybusinessNumber(String businessNumber);

    long countByStatus(Status status);
    long countByBusinessType(BusinessType businessType);
    long countByStatusAndCreatedBy(Status status, User user);
    List<BusinessRegistration> findAllByOrderByCreatedAtDesc();
    Page<BusinessRegistration> findAll(Pageable pageable);

    List<BusinessRegistration> findByCreatedByOrderByCreatedAtDesc(User user);

    Page<BusinessRegistration> findByCreatedBy(User user, Pageable pageable);

    /** Columns match CommerceReportProvider. A null filter is ignored. */
    @Query("""
            SELECT b.businessNumber, b.businessName, b.ownerName, b.phone, b.email, b.status, b.createdAt, b.expiresAt
            FROM BusinessRegistration b
            WHERE (:ownerId IS NULL OR b.createdBy.id = :ownerId)
              AND (:status IS NULL OR b.status = :status)
              AND (CAST(:start AS LocalDateTime) IS NULL OR b.createdAt >= :start)
              AND (CAST(:end AS LocalDateTime) IS NULL OR b.createdAt < :end)
            ORDER BY b.id DESC
            """)
    Page<Object[]> findReportRows(Long ownerId, Status status, LocalDateTime start, LocalDateTime end, Pageable pageable);
}
