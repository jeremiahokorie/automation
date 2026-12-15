package com.automation.core.payment;

import com.automation.core.global.model.User;
import com.automation.core.payment.enums.TransactionStatus;
import com.automation.core.payment.model.Payment;
import com.automation.core.payment.repository.PaymentRepository;
import com.automation.core.reporting.dto.request.ReportRequest;
import com.automation.core.reporting.enums.ReportSource;
import com.automation.core.tracking.enums.ServiceType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Runs the report queries against an in-memory database, so the date filter itself is tested. */
@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:payments;MODE=MySQL;NON_KEYWORDS=USER,VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PaymentRepositoryDateTest {

    @Configuration
    @EntityScan("com.automation")
    @EnableJpaRepositories(basePackageClasses = PaymentRepository.class)
    static class Config {
    }

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);
    private static final LocalDate YESTERDAY = TODAY.minusDays(1);

    @Autowired
    private PaymentRepository payments;
    @Autowired
    private EntityManager em;

    private User citizen;

    @BeforeEach
    void setUp() {
        citizen = new User();
        citizen.setEmail("citizen@example.com");
        citizen.setFirstName("Ada");
        citizen.setLastName("Obi");
        em.persist(citizen);
    }

    @Test
    void aPaymentStartedLateYesterdayAndPaidTodayCountsToday() {
        save("5000", TransactionStatus.SUCCESS, YESTERDAY.atTime(23, 50), TODAY.atTime(0, 10));

        assertEquals(0, new BigDecimal("5000").compareTo(total(TODAY, TODAY)));
        assertEquals(0, BigDecimal.ZERO.compareTo(total(YESTERDAY, YESTERDAY)));
        assertEquals(1, rows(TODAY, TODAY).size());
        assertEquals(0, rows(YESTERDAY, YESTERDAY).size());
    }

    @Test
    void theMonthIsDecidedByTheDateOfPaymentToo() {
        LocalDate first = TODAY.withDayOfMonth(1);
        save("7000", TransactionStatus.SUCCESS, first.minusDays(1).atTime(23, 55), first.atTime(0, 5));

        assertEquals(0, new BigDecimal("7000").compareTo(total(first, TODAY)));
        assertEquals(0, BigDecimal.ZERO.compareTo(total(first.minusMonths(1), first.minusDays(1))));
    }

    @Test
    void failedAndPendingPaymentsNeverCount() {
        save("1000", TransactionStatus.FAILED, TODAY.atTime(9, 0), null);
        save("2000", TransactionStatus.PENDING, TODAY.atTime(10, 0), null);

        assertEquals(0, BigDecimal.ZERO.compareTo(total(TODAY, TODAY)));
        assertEquals(0, BigDecimal.ZERO.compareTo(total(null, null)));
        // Unpaid rows are still listed, by the date they were started.
        assertEquals(2, rows(TODAY, TODAY).size());
    }

    @Test
    void withNoDatesEverySuccessfulPaymentCounts() {
        save("1000", TransactionStatus.SUCCESS, LocalDateTime.of(2024, 3, 1, 12, 0), LocalDateTime.of(2024, 3, 1, 12, 1));
        save("2500", TransactionStatus.SUCCESS, YESTERDAY.atTime(8, 0), YESTERDAY.atTime(8, 2));
        save("4000", TransactionStatus.FAILED, TODAY.atTime(8, 0), null);

        assertEquals(0, new BigDecimal("3500").compareTo(total(null, null)));
        assertEquals(3, rows(null, null).size());
    }

    private void save(String amount, TransactionStatus status, LocalDateTime started, LocalDateTime paid) {
        Payment payment = Payment.builder()
                .reference(UUID.randomUUID().toString())
                .trackingReference("TRK-" + UUID.randomUUID())
                .serviceType(ServiceType.values()[0])
                .user(citizen)
                .amount(new BigDecimal(amount))
                .currency("NGN")
                .status(status)
                .paidAt(paid)
                .build();
        em.persist(payment);
        em.flush();
        // createdAt is set by Hibernate on insert, so backdate it directly.
        em.createQuery("update Payment p set p.createdAt = :started where p.id = :id")
                .setParameter("started", started).setParameter("id", payment.getId()).executeUpdate();
        em.clear();
        citizen = em.find(User.class, citizen.getId());
    }

    /** Bounds come from ReportRequest, exactly as the preview endpoint builds them. */
    private BigDecimal total(LocalDate from, LocalDate to) {
        ReportRequest request = range(from, to);
        return payments.sumReceived(null, null, null, request.startOrNull(), request.endExclusiveOrNull());
    }

    private List<Object[]> rows(LocalDate from, LocalDate to) {
        ReportRequest request = range(from, to);
        return payments.findReportRows(null, null, null, request.startOrNull(), request.endExclusiveOrNull(),
                PageRequest.of(0, 50)).getContent();
    }

    private static ReportRequest range(LocalDate from, LocalDate to) {
        return ReportRequest.builder().source(ReportSource.PAYMENTS).startDate(from).endDate(to).build();
    }
}
