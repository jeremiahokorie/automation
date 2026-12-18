package com.automation.core.permit;

import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.education.model.SchoolRegistration;
import com.automation.core.global.model.User;
import com.automation.core.lands.model.CustomaryAllocationApplication;
import com.automation.core.permit.enums.PermitStatus;
import com.automation.core.permit.model.PermitFlag;
import com.automation.core.permit.repository.PermitRecordRepository;
import com.automation.core.tracking.enums.ApplicationStatus;
import com.automation.core.tracking.model.ApplicationTracking;
import com.automation.core.tracking.model.ApplicationTrackingHistory;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The registry query against an in-memory database: joins to each application type, filters, search and order. */
@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:permits;MODE=MySQL;NON_KEYWORDS=USER,VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PermitRecordRepositoryTest {

    @Configuration
    @EntityScan("com.automation")
    @EnableJpaRepositories(basePackageClasses = PermitRecordRepository.class)
    static class Config {
    }

    private static final List<String> SERVICES = List.of("COMMERCE_BUSINESS", "COMMERCE_BUSINESS_RENEWAL", "SCHOOL_REG",
            "LANDS_CUSTOMARY", "LANDS_STATUTORY", "BASEPA_ENV", "BASEPA_ENV_RENEWAL", "LESSON_CENTRE_REG",
            "HEALTH_FACILITY_REG", "RESEARCH_ETHICS");

    @Autowired
    private PermitRecordRepository records;
    @Autowired
    private EntityManager em;

    @BeforeEach
    void setUp() {
        User ada = user("ada@x.ng", "Ada", "Obi");
        User chika = user("chika@x.ng", "Chika", "Eze");

        BusinessRegistration business = new BusinessRegistration();
        business.setBusinessName("Green Farms Ltd");
        business.setCreatedAt(LocalDateTime.now());
        business.setExpiresAt(LocalDateTime.now().plusYears(1));
        em.persist(business);
        ApplicationTracking biz = tracking("TRK-BIZ", ada, "COMMERCE_BUSINESS", business.getId(), ApplicationStatus.APPROVED,
                PermitStatus.ACTIVE, LocalDateTime.of(2026, 1, 10, 9, 0));
        flag(biz, false);
        flag(biz, true);

        SchoolRegistration school = new SchoolRegistration();
        school.setSchoolName("Unity Academy");
        school.setCreatedAt(LocalDateTime.now());
        em.persist(school);
        tracking("TRK-SCH", chika, "SCHOOL_REG", school.getId(), ApplicationStatus.APPROVED, PermitStatus.SUSPENDED,
                LocalDateTime.of(2026, 3, 1, 9, 0));

        CustomaryAllocationApplication land = new CustomaryAllocationApplication();
        land.setFirstName("John");
        land.setLastName("Okafor");
        em.persist(land);
        tracking("TRK-LAND", ada, "LANDS_CUSTOMARY", land.getId(), ApplicationStatus.APPROVED, PermitStatus.REVOKED,
                LocalDateTime.of(2026, 2, 1, 9, 0));

        // Not permits: still in review, and a service the registry doesn't know
        tracking("TRK-PEND", ada, "COMMERCE_BUSINESS", business.getId(), ApplicationStatus.IN_REVIEW, null, null);
        tracking("TRK-OLD", ada, "LEGACY", 1L, ApplicationStatus.APPROVED, PermitStatus.ACTIVE, LocalDateTime.of(2026, 4, 1, 9, 0));
        em.flush();
        em.clear();
    }

    @Test
    void listsOnlyIssuedPermitsNewestFirstWithHolderNames() {
        Page<Object[]> page = search(null, null, null, null);

        assertEquals(List.of("TRK-SCH", "TRK-LAND", "TRK-BIZ"), refs(page));
        assertEquals(List.of("Unity Academy", "John Okafor", "Green Farms Ltd"), page.map(r -> (String) r[1]).getContent());
        assertEquals(List.of("chika@x.ng", "ada@x.ng", "ada@x.ng"), page.map(r -> (String) r[2]).getContent());
        assertEquals(LocalDateTime.of(2026, 1, 10, 9, 0), page.getContent().get(2)[3]);
    }

    @Test
    void filtersByStatusServiceAndFlags() {
        assertEquals(List.of("TRK-SCH"), refs(search(PermitStatus.SUSPENDED, null, null, null)));
        assertEquals(List.of("TRK-LAND"), refs(search(PermitStatus.REVOKED, null, null, null)));
        assertEquals(List.of("TRK-SCH"), refs(search(null, "SCHOOL_REG", null, null)));
        assertEquals(List.of("TRK-BIZ"), refs(search(null, null, true, null)));
        assertEquals(List.of("TRK-SCH", "TRK-LAND"), refs(search(null, null, false, null)));
        assertEquals(List.of(), refs(search(PermitStatus.SUSPENDED, null, true, null)));
    }

    @Test
    void searchMatchesHolderEmailOrReferenceIgnoringCase() {
        assertEquals(List.of("TRK-BIZ"), refs(search(null, null, null, "%green%")));
        assertEquals(List.of("TRK-LAND"), refs(search(null, null, null, "%okafor%")));
        assertEquals(List.of("TRK-SCH"), refs(search(null, null, null, "%chika@%")));
        assertEquals(List.of("TRK-LAND", "TRK-BIZ"), refs(search(null, null, null, "%ada@x%")));
        assertEquals(List.of("TRK-LAND"), refs(search(null, null, null, "%trk-land%")));
        assertEquals(List.of(), refs(search(null, null, null, "%nothing%")));
    }

    @Test
    void pagesAndCounts() {
        Page<Object[]> first = records.search(SERVICES, null, null, false, false, null, PageRequest.of(0, 2));
        assertEquals(3, first.getTotalElements());
        assertEquals(List.of("TRK-SCH", "TRK-LAND"), refs(first));
        assertEquals(List.of("TRK-BIZ"), refs(records.search(SERVICES, null, null, false, false, null, PageRequest.of(1, 2))));
    }

    @Test
    void singlePermitIsFoundOnlyOnceApproved() {
        assertEquals("Green Farms Ltd", records.findIssued("TRK-BIZ", SERVICES).get(0)[1]);
        assertTrue(records.findIssued("TRK-PEND", SERVICES).isEmpty());
        assertTrue(records.findIssued("TRK-OLD", SERVICES).isEmpty());
    }

    private Page<Object[]> search(PermitStatus status, String serviceId, Boolean flagged, String pattern) {
        return records.search(SERVICES, status, serviceId, Boolean.TRUE.equals(flagged), Boolean.FALSE.equals(flagged),
                pattern, PageRequest.of(0, 10));
    }

    private static List<String> refs(Page<Object[]> page) {
        return page.getContent().stream().map(r -> ((ApplicationTracking) r[0]).getTrackingReference()).toList();
    }

    private User user(String email, String first, String last) {
        User user = new User();
        user.setEmail(email);
        user.setFirstName(first);
        user.setLastName(last);
        em.persist(user);
        return user;
    }

    private ApplicationTracking tracking(String ref, User user, String serviceId, Long applicationId, ApplicationStatus status,
                                         PermitStatus permitStatus, LocalDateTime approvedAt) {
        ApplicationTracking tracking = ApplicationTracking.builder().trackingReference(ref).user(user).serviceId(serviceId)
                .applicationId(applicationId).currentStatus(status).currentStage(status.name()).permitStatus(permitStatus).build();
        em.persist(tracking);
        if (approvedAt != null) {
            ApplicationTrackingHistory approved = ApplicationTrackingHistory.builder().tracking(tracking)
                    .status(ApplicationStatus.APPROVED).stage("APPROVED").build();
            em.persist(approved);
            em.flush();
            // createdAt is set by Hibernate on insert; move it to the approval date under test
            em.createQuery("UPDATE ApplicationTrackingHistory h SET h.createdAt = :at WHERE h.id = :id")
                    .setParameter("at", approvedAt).setParameter("id", approved.getId()).executeUpdate();
        }
        return tracking;
    }

    private void flag(ApplicationTracking tracking, boolean dismissed) {
        em.persist(PermitFlag.builder().tracking(tracking).reason("Premises closed at inspection")
                .flaggedByName("Officer").flaggedAt(LocalDateTime.now())
                .dismissedAt(dismissed ? LocalDateTime.now() : null).build());
    }

    @SuppressWarnings("unused")
    private static String debug(Page<Object[]> page) {
        return page.getContent().stream().map(Arrays::toString).toList().toString();
    }
}
