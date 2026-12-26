package com.automation.core.permit.repository;

import com.automation.core.permit.enums.PermitStatus;
import com.automation.core.tracking.model.ApplicationTracking;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Issued permits: approved tracking records joined to the application they belong to (by serviceId and
 * applicationId, which also covers renewals whose inspection moved on to a newer tracking record).
 * Each row is {tracking, holder name, applicant email, issued at}.
 */
public interface PermitRecordRepository extends Repository<ApplicationTracking, Long> {

    String HOLDER = """
            COALESCE(b.businessName, e.applicantName, e.facilityName, s.schoolName, lc.centreName, hf.facilityName,
                     r.principalInvestigator,
                     CASE WHEN ca.id IS NOT NULL THEN TRIM(CONCAT(COALESCE(ca.firstName, ''), ' ', COALESCE(ca.lastName, ''))) END,
                     CASE WHEN st.id IS NOT NULL THEN TRIM(CONCAT(COALESCE(st.firstName, ''), ' ', COALESCE(st.lastName, ''))) END,
                     v.ownerName,
                     TRIM(CONCAT(COALESCE(u.firstName, ''), ' ', COALESCE(u.lastName, ''))))""";

    String ISSUED_AT = """
            COALESCE((SELECT MAX(h.createdAt) FROM ApplicationTrackingHistory h
                      WHERE h.tracking = t AND h.status = com.automation.core.tracking.enums.ApplicationStatus.APPROVED),
                     t.updatedAt)""";

    String FROM = """
            FROM ApplicationTracking t JOIN t.user u
            LEFT JOIN BusinessRegistration b ON b.id = t.applicationId AND t.serviceId IN ('COMMERCE_BUSINESS', 'COMMERCE_BUSINESS_RENEWAL')
            LEFT JOIN EnvironmentApplication e ON e.id = t.applicationId AND t.serviceId IN ('BASEPA_ENV', 'BASEPA_ENV_RENEWAL')
            LEFT JOIN SchoolRegistration s ON s.id = t.applicationId AND t.serviceId = 'SCHOOL_REG'
            LEFT JOIN LessonCentre lc ON lc.id = t.applicationId AND t.serviceId = 'LESSON_CENTRE_REG'
            LEFT JOIN HealthFacility hf ON hf.id = t.applicationId AND t.serviceId = 'HEALTH_FACILITY_REG'
            LEFT JOIN ResearchEthicalApproval r ON r.id = t.applicationId AND t.serviceId = 'RESEARCH_ETHICS'
            LEFT JOIN CustomaryAllocationApplication ca ON ca.id = t.applicationId AND t.serviceId = 'LANDS_CUSTOMARY'
            LEFT JOIN StatutoryAllocationApplication st ON st.id = t.applicationId AND t.serviceId = 'LANDS_STATUTORY'
            LEFT JOIN CommercialVehicleLicence v ON v.id = t.applicationId AND t.serviceId IN ('TRANSPORT_VEHICLE_LICENCE', 'TRANSPORT_VEHICLE_LICENCE_RENEWAL')
            """;

    String OPEN_FLAG = """
            EXISTS (SELECT f.id FROM PermitFlag f WHERE f.tracking = t AND f.dismissedAt IS NULL AND f.resolvedByAction IS NULL)""";

    String FILTER = """
            WHERE t.currentStatus = com.automation.core.tracking.enums.ApplicationStatus.APPROVED
              AND t.serviceId IN :services
              AND (:status IS NULL OR t.permitStatus = :status)
              AND (:serviceId IS NULL OR t.serviceId = :serviceId)
              AND (:onlyFlagged = FALSE OR\s""" + OPEN_FLAG + """
            )
              AND (:onlyUnflagged = FALSE OR NOT\s""" + OPEN_FLAG + """
            )
              AND (:search IS NULL OR LOWER(t.trackingReference) LIKE :search OR LOWER(u.email) LIKE :search
                   OR LOWER(""" + HOLDER + """
            ) LIKE :search)
            """;

    /**
     * @param services     the known service type names; other tracking records are not permits
     * @param search       lower-case LIKE pattern, or null
     */
    @Query(value = "SELECT t, " + HOLDER + ", u.email, " + ISSUED_AT + " AS issuedAt " + FROM + FILTER
            + " ORDER BY issuedAt DESC, t.id DESC",
            countQuery = "SELECT COUNT(t) " + FROM + FILTER)
    Page<Object[]> search(Collection<String> services, PermitStatus status, String serviceId, boolean onlyFlagged,
                          boolean onlyUnflagged, String search, Pageable pageable);

    @Query("SELECT t, " + HOLDER + ", u.email, " + ISSUED_AT + " " + FROM + """
            WHERE t.trackingReference = :trackingReference
              AND t.currentStatus = com.automation.core.tracking.enums.ApplicationStatus.APPROVED
              AND t.serviceId IN :services
            """)
    List<Object[]> findIssued(String trackingReference, Collection<String> services);
}
