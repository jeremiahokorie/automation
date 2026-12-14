package com.automation.core.inspection.repository;

import java.util.Optional;
import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.inspection.model.Inspection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InspectionRepository extends JpaRepository<Inspection, Long> {
    List<Inspection> findAllByOrderByCreatedAtDesc();
    Page<Inspection> findAll(Pageable pageable);

    Optional<Inspection> findByTrackingReference(String trackingReference);
    Optional<Inspection> findFirstByBusinessRegistrationIdOrderByIdDesc(Long id);
    Optional<Inspection> findFirstByEnvironmentIdOrderByIdDesc(Long id);
    Optional<Inspection> findFirstBySchoolRegistrationIdOrderByIdDesc(Long id);
    Optional<Inspection> findFirstByHealthFacilityRegistrationIdOrderByIdDesc(Long id);
    Optional<Inspection> findFirstByLessonCentreRegistrationIdOrderByIdDesc(Long id);
    Optional<Inspection> findFirstByResearchEthicalApprovalIdOrderByIdDesc(Long id);
    Optional<Inspection> findFirstByCustomaryAllocationApplicationIdOrderByIdDesc(Long id);
    Optional<Inspection> findFirstByStatutoryAllocationApplicationIdOrderByIdDesc(Long id);
}
