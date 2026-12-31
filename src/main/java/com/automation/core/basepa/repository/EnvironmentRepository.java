package com.automation.core.basepa.repository;

import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.Query;
import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.global.model.User;
import com.automation.util.enums.Status;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EnvironmentRepository extends JpaRepository<EnvironmentApplication, Long> {
    /** Ignores case on every database: MySQL does so by itself, PostgreSQL does not. */
    @Query("select x from EnvironmentApplication x where lower(x.email) = lower(:email)")
    EnvironmentApplication findByemail(@Param("email") String email);

    Optional<EnvironmentApplication> findByoperationalLicenseNumber(String operationalLicenseNumber);

    long countByStatus(Status status);

    long countByStatusAndCreatedBy(Status status, User user);

    long countByCreatedBy(User user);

    List<EnvironmentApplication> findAllByOrderByCreatedAtDesc();

    Page<EnvironmentApplication> findAll(Pageable pageable);

    List<EnvironmentApplication> findByCreatedByOrderByCreatedAtDesc(User user);

    Page<EnvironmentApplication> findByCreatedBy(User user, Pageable pageable);

    /** Columns match BasepaReportProvider. A null filter is ignored. */
    @Query("""
            SELECT e.applicantName, e.facilityName, e.industryType, e.permitType, e.phone, e.email, e.status, e.createdAt, e.expiresAt
            FROM EnvironmentApplication e
            WHERE (:ownerId IS NULL OR e.createdBy.id = :ownerId)
              AND (:status IS NULL OR e.status = :status)
              AND (CAST(:start AS LocalDateTime) IS NULL OR e.createdAt >= :start)
              AND (CAST(:end AS LocalDateTime) IS NULL OR e.createdAt < :end)
            ORDER BY e.id DESC
            """)
    Page<Object[]> findReportRows(Long ownerId, Status status, LocalDateTime start, LocalDateTime end, Pageable pageable);
}
