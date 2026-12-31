package com.automation.core.lands.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.automation.core.lands.model.CertificateOfOccupancy;
import com.automation.util.enums.Status;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface CertificateOfOccupancyRepository extends JpaRepository<CertificateOfOccupancy, Long> {
    List<CertificateOfOccupancy> findByCreatedAtBetween(LocalDateTime localDateTime, LocalDateTime localDateTime1);
    long countByStatus(Status status);
    /** Ignores case on every database: MySQL does so by itself, PostgreSQL does not. */
    @Query("select x from CertificateOfOccupancy x where lower(x.applicantEmail) = lower(:email)")
    List<CertificateOfOccupancy> findByApplicantEmail(@Param("email") String email);
}
