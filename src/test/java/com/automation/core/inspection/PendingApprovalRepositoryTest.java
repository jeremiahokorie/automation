package com.automation.core.inspection;

import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.PendingApproval;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.util.enums.Status;
import jakarta.persistence.EntityManager;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The pending-approval query against an in-memory database: who is included, the filter, the order and the counts. */
@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pending;MODE=MySQL;NON_KEYWORDS=USER,VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PendingApprovalRepositoryTest {

    @Configuration
    @EntityScan("com.automation")
    @EnableJpaRepositories(basePackageClasses = InspectionRepository.class)
    static class Config {
    }

    static final LocalDateTime T = LocalDateTime.of(2026, 12, 1, 9, 0);

    @Autowired InspectionRepository inspections;
    @Autowired EntityManager em;

    @Test
    void listsOnlyPaidUndecidedApplicationsLongestWaitingFirst() {
        // Included: paid or pre-payment, undecided. stageEnteredAt wins; createdAt is the fallback.
        save("reviewed-paid", PaymentStatus.PAID, Status.REVIEWED, T.plusDays(3), T);
        save("pending-prepayment", null, Status.PENDING, null, T.plusDays(1));
        save("under-review-paid", PaymentStatus.PAID, Status.UNDER_REVIEW, T.plusDays(2), T.minusDays(5));
        save("verified-paid", PaymentStatus.PAID, Status.VERIFIED, T.plusDays(1), T); // same moment: lower id first
        // Left out: awaiting payment, or decided
        save("unpaid", PaymentStatus.UNPAID, Status.PENDING, T.minusDays(9), T.minusDays(9));
        save("unpaid-reviewed", PaymentStatus.UNPAID, Status.REVIEWED, T.minusDays(9), T.minusDays(9));
        save("approved", PaymentStatus.PAID, Status.APPROVED, T.minusDays(9), T.minusDays(9));
        save("rejected", null, Status.REJECTED, T.minusDays(9), T.minusDays(9));
        save("cancelled", PaymentStatus.PAID, Status.CANCELLED, T.minusDays(9), T.minusDays(9));
        em.flush();
        em.clear();

        assertEquals(List.of("pending-prepayment", "verified-paid", "under-review-paid", "reviewed-paid"),
                names(PendingApproval.statuses(null)));
        assertEquals(List.of("pending-prepayment", "under-review-paid"),
                names(PendingApproval.statuses(PendingApproval.WaitingOn.OFFICER)));
        assertEquals(List.of("verified-paid", "reviewed-paid"),
                names(PendingApproval.statuses(PendingApproval.WaitingOn.SUPERADMIN)));

        long officer = inspections.countPendingApproval(PendingApproval.WAITING_ON_OFFICER);
        long superAdmin = inspections.countPendingApproval(PendingApproval.WAITING_ON_SUPER_ADMIN);
        assertEquals(2, officer);
        assertEquals(2, superAdmin);
        assertEquals(4, inspections.countPendingApproval(PendingApproval.UNDECIDED));

        Page<Inspection> firstPage = inspections.findPendingApproval(PendingApproval.UNDECIDED, PageRequest.of(0, 3));
        assertEquals(4, firstPage.getTotalElements());
        assertEquals(3, firstPage.getContent().size());
        // Each one listed is pending by the same rule the override uses
        firstPage.forEach(i -> assertEquals(true, PendingApproval.isPendingApproval(i)));
    }

    private List<String> names(java.util.Set<Status> statuses) {
        return inspections.findPendingApproval(statuses, PageRequest.of(0, 20)).map(Inspection::getApplicantName).getContent();
    }

    private void save(String name, PaymentStatus payment, Status status, LocalDateTime stageEnteredAt, LocalDateTime createdAt) {
        Inspection inspection = new Inspection();
        inspection.setApplicantName(name);
        inspection.setPaymentStatus(payment);
        inspection.setStatus(status);
        inspection.setStageEnteredAt(stageEnteredAt);
        em.persist(inspection);
        inspection.setCreatedAt(createdAt); // after persist: @PrePersist sets it to now

    }
}
