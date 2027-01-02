package com.automation.core.approval.repository;

import com.automation.core.approval.model.ApplicationApprovalStep;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ApplicationApprovalStepRepository extends JpaRepository<ApplicationApprovalStep, Long> {

    List<ApplicationApprovalStep> findByInspectionIdOrderByLevelNoAsc(Long inspectionId);

    boolean existsByInspectionIdAndActedByEmail(Long inspectionId, String actedByEmail);

    @Modifying(flushAutomatically = true)
    @Query("delete from ApplicationApprovalStep s where s.inspectionId = :inspectionId")
    void deleteSteps(@Param("inspectionId") Long inspectionId);
}
