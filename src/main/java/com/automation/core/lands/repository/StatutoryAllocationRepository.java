package com.automation.core.lands.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.automation.core.lands.model.StatutoryAllocation;
import com.automation.util.enums.Status;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface StatutoryAllocationRepository extends JpaRepository<StatutoryAllocation, Long> {

    List<StatutoryAllocation> findByCreatedAtBetween(LocalDateTime localDateTime, LocalDateTime localDateTime1);

    /** Ignores case on every database: MySQL does so by itself, PostgreSQL does not. */
    @Query("select x from StatutoryAllocation x where lower(x.applicantEmail) = lower(:applicantEmail)")
    List<StatutoryAllocation> findByApplicantEmail(@Param("applicantEmail") String applicantEmail);

    long countByStatus(Status status);
}
