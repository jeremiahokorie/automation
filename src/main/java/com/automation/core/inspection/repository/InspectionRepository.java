package com.automation.core.inspection.repository;

import java.util.Optional;
import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.inspection.model.Inspection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.automation.util.enums.Status;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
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
    Optional<Inspection> findFirstByCommercialVehicleLicenceIdOrderByIdDesc(Long id);

    /** Locks the row, so two decisions on one application cannot race. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Inspection i where i.id = :id")
    Optional<Inspection> findByIdForUpdate(@Param("id") Long id);

    /**
     * Applications pending approval ({@code PendingApproval}): paid or from before online payment, with one of
     * {@code statuses}. Longest waiting first: by when they reached their stage (or were created), then by id.
     */
    @Query(value = "select i from Inspection i where " + PENDING_APPROVAL
            + " order by coalesce(i.stageEnteredAt, i.createdAt) asc, i.id asc",
            countQuery = "select count(i) from Inspection i where " + PENDING_APPROVAL)
    Page<Inspection> findPendingApproval(@Param("statuses") Collection<Status> statuses, Pageable pageable);

    @Query("select count(i) from Inspection i where " + PENDING_APPROVAL)
    long countPendingApproval(@Param("statuses") Collection<Status> statuses);

    /** Pending applications at a level of one of {@code roles} where {@code email} has not already decided a level. */
    @Query(value = "select i from Inspection i where " + AWAITING_APPROVER
            + " order by coalesce(i.stageEnteredAt, i.createdAt) asc, i.id asc",
            countQuery = "select count(i) from Inspection i where " + AWAITING_APPROVER)
    Page<Inspection> findAwaitingApprover(@Param("roles") Collection<String> roles, @Param("email") String email,
                                          @Param("statuses") Collection<Status> statuses, Pageable pageable);

    String AWAITING_APPROVER = "i.approvalCurrentRole in :roles and i.status in :statuses"
            + " and (i.paymentStatus is null or i.paymentStatus = com.automation.core.payment.enums.PaymentStatus.PAID)"
            + " and not exists (select s.id from ApplicationApprovalStep s"
            + " where s.inspectionId = i.id and s.actedByEmail = :email)";

    String PENDING_APPROVAL = "(i.paymentStatus is null or i.paymentStatus = com.automation.core.payment.enums.PaymentStatus.PAID)"
            + " and i.status in :statuses";
}
