package com.automation.core.demandnotice;

import com.automation.config.DemandNoticeProperties;
import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.demandnotice.dto.request.*;
import com.automation.core.demandnotice.dto.response.DemandNoticeDashboard;
import com.automation.core.demandnotice.dto.response.DemandNoticeResponse;
import com.automation.core.demandnotice.dto.response.MdaTotals;
import com.automation.core.demandnotice.enums.*;
import com.automation.core.demandnotice.model.DemandNotice;
import com.automation.core.demandnotice.repository.DemandNoticeEventRepository;
import com.automation.core.demandnotice.repository.DemandNoticeRepository;
import com.automation.core.demandnotice.service.*;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.mda.model.mdaModel;
import com.automation.core.mda.repository.mdaRepository;
import com.automation.core.payment.enums.TransactionStatus;
import com.automation.core.payment.model.Payment;
import com.automation.core.payment.repository.PaymentRepository;
import com.automation.core.revenue.model.RevenueHead;
import com.automation.core.revenue.repository.RevenueHeadRepository;
import com.automation.core.settings.dto.response.BrandingResponse;
import com.automation.core.settings.service.BrandingService;
import com.automation.core.tracking.enums.ServiceType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * The whole demand notice lifecycle through the real services and queries on an in-memory database: preparation
 * rules, approval by a different super admin, issue, service, payment, revision, waivers, cancellation, objections and
 * enforcement with its due-process checks.
 */
@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:demandnotice;MODE=MySQL;NON_KEYWORDS=USER,VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({DemandNoticeService.class, DemandNoticeAdjustmentService.class, DemandNoticeEnforcementService.class,
        DemandNoticeSettlement.class, DemandNoticeRules.class, DemandNoticeSupport.class, DemandNoticeNumbering.class,
        DemandNoticeNotifier.class, DemandNoticeProperties.class})
class DemandNoticeLifecycleTest {

    @Configuration
    @EntityScan("com.automation")
    @EnableJpaRepositories(basePackageClasses = {DemandNoticeRepository.class, UserRepository.class, BusinessRepository.class,
            mdaRepository.class, RevenueHeadRepository.class, PaymentRepository.class})
    static class Config {
    }

    @MockitoBean BrandingService brandingService;

    @Autowired DemandNoticeService notices;
    @Autowired DemandNoticeAdjustmentService adjustments;
    @Autowired DemandNoticeEnforcementService enforcement;
    @Autowired DemandNoticeSettlement settlement;
    @Autowired DemandNoticeRepository noticeRepository;
    @Autowired DemandNoticeEventRepository events;
    @Autowired EntityManager em;

    User staff;
    User superAdmin;
    User otherSuperAdmin;
    User payer;
    User stranger;
    mdaModel health;
    mdaModel lands;
    RevenueHead hospitalLevy;
    RevenueHead groundRent;
    RevenueHead signage;

    @BeforeEach
    void setUp() {
        when(brandingService.get()).thenReturn(new BrandingResponse("Abia Revenue Portal", null, null, null, null));
        staff = user("staff@x.ng", "Sade", "Staff");
        superAdmin = user("sa@x.ng", "Ada", "Admin");
        otherSuperAdmin = user("sa2@x.ng", "Obi", "Admin");
        payer = user("payer@x.ng", "Chika", "Eze");
        stranger = user("other@x.ng", "Uche", "Okafor");
        health = persist(mdaModel.builder().name("Ministry of Health").code("MOH").build());
        lands = persist(mdaModel.builder().name("Ministry of Lands").code("MOL").build());
        hospitalLevy = persist(RevenueHead.builder().name("Hospital Levy").revenueHeadCode("HL").amount(BigDecimal.ONE)
                .mdas(new ArrayList<>(List.of(health))).build());
        groundRent = persist(RevenueHead.builder().name("Ground Rent").revenueHeadCode("GR").amount(BigDecimal.ONE)
                .mdas(new ArrayList<>(List.of(lands))).build());
        signage = persist(RevenueHead.builder().name("Signage Fee").revenueHeadCode("SG").amount(BigDecimal.ONE)
                .mdas(new ArrayList<>()).build());
        asStaff();
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    // --- preparation rules ---

    @Test
    void aStandardNoticeIsForOneMdaAndAConsolidatedOneBundlesSeveral() {
        assertStatus(HttpStatus.BAD_REQUEST, () -> notices.create(request(DemandNoticeType.STANDARD,
                line(health, hospitalLevy, "100000"), line(lands, groundRent, "50000"))));
        assertStatus(HttpStatus.BAD_REQUEST, () -> notices.create(request(DemandNoticeType.CONSOLIDATED,
                line(health, hospitalLevy, "100000"))));
        assertStatus(HttpStatus.BAD_REQUEST, () -> notices.create(request(DemandNoticeType.STANDARD,
                line(lands, hospitalLevy, "100000"))), "Hospital Levy is not collected by Ministry of Lands");

        DemandNoticeResponse cdn = notices.create(request(DemandNoticeType.CONSOLIDATED,
                line(health, hospitalLevy, "100000"), line(lands, groundRent, "50000"), line(lands, signage, "5000")));
        assertEquals(DemandNoticeStatus.DRAFT, cdn.status());
        assertEquals(new BigDecimal("155000.00"), cdn.total().setScale(2));
        assertEquals("Chika Eze", cdn.payerName());
        assertEquals("12 Aba Road, Umuahia", cdn.payerAddress());
        assertTrue(cdn.actions().containsAll(List.of("EDIT", "SUBMIT")));

        // The liability picker only offers revenue items the MDA collects, plus those tied to no MDA
        assertEquals(List.of("Ground Rent", "Signage Fee"), notices.revenueItems(lands.getId()).stream()
                .map(com.automation.core.demandnotice.dto.response.RevenueItemOption::name).toList());
        assertEquals(3, notices.revenueItems(null).size());
    }

    @Test
    void theSameLiabilityCannotBeBilledTwice() {
        assertStatus(HttpStatus.BAD_REQUEST, () -> notices.create(request(DemandNoticeType.STANDARD,
                line(health, hospitalLevy, "100000"), line(health, hospitalLevy, "100000"))), "overlapping periods");

        Long first = notices.create(request(DemandNoticeType.STANDARD, line(health, hospitalLevy, "100000"))).id();
        notices.submit(first);
        Long second = notices.create(request(DemandNoticeType.STANDARD, line(health, hospitalLevy, "80000"))).id();
        assertStatus(HttpStatus.CONFLICT, () -> notices.submit(second), "already billed to this payer");
    }

    // --- approval ---

    @Test
    void onlyAnotherSuperAdminCanApproveOrReject() {
        Long id = notices.create(request(DemandNoticeType.STANDARD, line(health, hospitalLevy, "100000"))).id();
        notices.submit(id);

        AccessDeniedException denied = assertThrows(AccessDeniedException.class, () -> notices.approve(id, null));
        assertEquals("Only a super admin or global admin can make this decision on a demand notice", denied.getMessage());

        // A super admin who prepared and submitted a notice cannot approve it
        asSuperAdmin(superAdmin);
        Long own = notices.create(request(DemandNoticeType.STANDARD, line(lands, groundRent, "40000"))).id();
        notices.submit(own);
        assertStatus(HttpStatus.FORBIDDEN, () -> notices.approve(own, null));

        assertStatus(HttpStatus.BAD_REQUEST, () -> notices.reject(id, "no"));
        DemandNoticeResponse rejected = notices.reject(id, "The period is wrong, please check");
        assertEquals(DemandNoticeStatus.REJECTED, rejected.status());
        assertEquals("Ada Admin", rejected.decidedBy());

        asStaff();
        notices.update(id, request(DemandNoticeType.STANDARD, line(health, hospitalLevy, "90000")));
        notices.submit(id);
        asSuperAdmin(superAdmin);
        assertEquals(DemandNoticeStatus.APPROVED, notices.approve(id, "Checked").status());
    }

    // --- issue, service, payment ---

    @Test
    void anIssuedConsolidatedNoticeIsNumberedServedPaidInPartsAndSettled() {
        DemandNoticeResponse issued = approvedAndIssued(request(DemandNoticeType.CONSOLIDATED,
                line(health, hospitalLevy, "100000"), line(lands, groundRent, "50000")));
        String number = issued.noticeNumber();
        assertEquals("CDN-" + Year.now().getValue() + "-000001", number);
        assertEquals(DemandNoticeStatus.ISSUED, issued.status());
        assertEquals(64, issued.documentSha256().length());
        assertTrue(new String(notices.document(issued.id()).content(), 0, 5).startsWith("%PDF"));
        assertThrows(ApiException.class, () -> notices.update(issued.id(), request(DemandNoticeType.STANDARD,
                line(health, hospitalLevy, "1"))), "an issued notice is never edited");

        LocalDateTime servedAt = LocalDateTime.now().minusDays(1);
        assertStatus(HttpStatus.BAD_REQUEST, () -> notices.recordService(issued.id(),
                new ServiceRequest(ServiceMethod.PERSONAL, servedAt, "Chika Eze", null, null)), "before the notice was issued");
        backdateIssue(issued.id(), 3);
        assertStatus(HttpStatus.BAD_REQUEST, () -> notices.recordService(issued.id(),
                new ServiceRequest(ServiceMethod.REGISTERED_POST, servedAt, "Chika Eze", null, null)), "proof of service");
        assertStatus(HttpStatus.BAD_REQUEST, () -> notices.recordService(issued.id(),
                new ServiceRequest(ServiceMethod.PERSONAL, LocalDateTime.now().plusDays(1), "Chika Eze", null, null)));
        DemandNoticeResponse served = notices.recordService(issued.id(),
                new ServiceRequest(ServiceMethod.PERSONAL, servedAt, "Chika Eze, owner", null, null));
        assertEquals(DemandNoticeStatus.SERVED, served.status());
        assertEquals(servedAt.toLocalDate().plusDays(30), served.dueDate());
        assertEquals(servedAt.toLocalDate().plusDays(30), served.objectionDeadline());
        assertEquals("Sade Staff", served.service().servedBy());

        settlement.apply(payment("P-1", number, "120000"));
        DemandNotice notice = noticeRepository.findById(issued.id()).orElseThrow();
        assertEquals(DemandNoticeStatus.PART_PAID, notice.getStatus());
        assertEquals(0, new BigDecimal("100000").compareTo(notice.getLines().get(0).getPaid()), "paid in line order");
        assertEquals(0, new BigDecimal("20000").compareTo(notice.getLines().get(1).getPaid()));

        Payment again = payment("P-2", number, "40000");
        settlement.apply(again);
        settlement.apply(again); // the webhook and the callback page both report it
        assertEquals(DemandNoticeStatus.SETTLED, notice.getStatus());
        DemandNoticeResponse settled = notices.get(issued.id());
        assertEquals(0, new BigDecimal("10000").compareTo(settled.payments().get(1).excess()), "overpayment is kept for refund");
        assertEquals(2, settled.payments().size());

        DemandNoticeDashboard dashboard = notices.dashboard();
        assertEquals(1L, dashboard.countsByStatus().get("SETTLED"));
        MdaTotals landsTotals = dashboard.byMda().stream().filter(t -> t.mdaName().equals("Ministry of Lands")).findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("50000").compareTo(landsTotals.paid()));
        assertEquals(0, BigDecimal.ZERO.compareTo(landsTotals.outstanding()));
    }

    // --- revision ---

    @Test
    void aRevisionReplacesTheNoticeAndKeepsWhatWasPaid() {
        DemandNoticeResponse original = approvedAndIssued(request(DemandNoticeType.STANDARD, line(health, hospitalLevy, "100000")));
        settlement.apply(payment("P-1", original.noticeNumber(), "30000"));

        asStaff();
        DemandNoticeResponse revision = notices.revise(original.id(), new RevisionRequest("Assessment corrected after audit",
                List.of(line(health, hospitalLevy, "120000"))));
        assertEquals(1, revision.revisionNumber());
        assertStatus(HttpStatus.CONFLICT, () -> notices.revise(original.id(), new RevisionRequest("A second revision attempt", null)));
        notices.submit(revision.id());
        asSuperAdmin(otherSuperAdmin);
        notices.approve(revision.id(), null);
        asStaff();
        DemandNoticeResponse issued = notices.issue(revision.id());

        assertEquals(original.noticeNumber() + "-R1", issued.noticeNumber());
        assertEquals(DemandNoticeStatus.PART_PAID, issued.status());
        assertEquals(0, new BigDecimal("90000").compareTo(issued.balance()));
        assertEquals(PaymentSource.CARRIED_FORWARD, issued.payments().get(0).source());
        DemandNoticeResponse replaced = notices.get(original.id());
        assertEquals(DemandNoticeStatus.SUPERSEDED, replaced.status());
        assertEquals(issued.noticeNumber(), replaced.supersededBy().noticeNumber());

        // Paid later against the old notice number: goes to the revision
        settlement.apply(payment("P-2", original.noticeNumber(), "90000"));
        assertEquals(DemandNoticeStatus.SETTLED, notices.get(issued.id()).status());
        assertEquals(DemandNoticeStatus.SUPERSEDED, notices.get(original.id()).status());
        assertNotEquals(new String(notices.document(original.id()).content()).length(), 0);
    }

    // --- waivers, concessions, cancellations ---

    @Test
    void waiversAndConcessionsNeedAnotherSuperAdminAndStayWithinTheLimits() {
        DemandNoticeLineRequest withPenalty = new DemandNoticeLineRequest(health.getId(), hospitalLevy.getId(), null,
                "Health Levy Law 2019, s.4", LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31),
                new BigDecimal("100000"), new BigDecimal("10000"), new BigDecimal("5000"));
        DemandNoticeResponse issued = approvedAndIssued(new DemandNoticeRequest(payer.getId(), null, DemandNoticeType.STANDARD,
                null, null, List.of(withPenalty)));
        asStaff();
        assertStatus(HttpStatus.BAD_REQUEST, () -> adjustments.request(issued.id(),
                new AdjustmentRequest(AdjustmentType.WAIVER, new BigDecimal("1000"), null, "Late payment was our fault", null)));
        assertStatus(HttpStatus.CONFLICT, () -> adjustments.request(issued.id(), new AdjustmentRequest(AdjustmentType.WAIVER,
                new BigDecimal("20000"), 1, "Late payment was our fault", "Revenue Law s.40")), "at most 15000");

        Long waiverId = adjustments.request(issued.id(), new AdjustmentRequest(AdjustmentType.WAIVER, new BigDecimal("15000"), 1,
                "Late payment was our fault", "Revenue Law s.40")).adjustments().get(0).id();
        assertStatus(HttpStatus.CONFLICT, () -> adjustments.request(issued.id(), new AdjustmentRequest(AdjustmentType.CONCESSION,
                new BigDecimal("100"), null, "Second request while one is pending", "Revenue Law s.41")));
        assertThrows(AccessDeniedException.class, () -> adjustments.approve(issued.id(), waiverId, null));

        asSuperAdmin(otherSuperAdmin);
        DemandNoticeResponse waived = adjustments.approve(issued.id(), waiverId, "Agreed");
        assertEquals(0, new BigDecimal("100000").compareTo(waived.balance()));
        assertEquals(DecisionStatus.APPROVED, waived.adjustments().get(0).status());

        asStaff();
        settlement.apply(payment("P-1", issued.noticeNumber(), "1000"));
        assertStatus(HttpStatus.CONFLICT, () -> adjustments.request(issued.id(), new AdjustmentRequest(AdjustmentType.CANCELLATION,
                null, null, "Raised against the wrong payer", null)), "Use a concession");
    }

    @Test
    void anUnpaidNoticeCanBeCancelledOnApproval() {
        DemandNoticeResponse issued = approvedAndIssued(request(DemandNoticeType.STANDARD, line(lands, groundRent, "40000")));
        asStaff();
        Long id = adjustments.request(issued.id(), new AdjustmentRequest(AdjustmentType.CANCELLATION, null, null,
                "Raised against the wrong payer", null)).adjustments().get(0).id();
        asSuperAdmin(superAdmin);
        DemandNoticeResponse cancelled = adjustments.approve(issued.id(), id, null);
        assertEquals(DemandNoticeStatus.CANCELLED, cancelled.status());
        assertEquals("Raised against the wrong payer", cancelled.closedReason());
        assertTrue(notices.document(issued.id()).content().length > 0);
        assertTrue(events.findByNoticeIdOrderByPerformedAtDescIdDesc(issued.id()).stream()
                .anyMatch(e -> e.getAction() == DemandNoticeAction.CANCELLED));
    }

    // --- objections and enforcement ---

    @Test
    void enforcementFollowsDueProcess() {
        DemandNoticeResponse issued = approvedAndIssued(request(DemandNoticeType.STANDARD, line(lands, groundRent, "40000")));
        asStaff();
        assertStatus(HttpStatus.CONFLICT, () -> enforcement.step(issued.id(), EnforcementStage.REMINDER, null), "Record service");

        backdateIssue(issued.id(), 60);
        notices.recordService(issued.id(), new ServiceRequest(ServiceMethod.PERSONAL, LocalDateTime.now().minusDays(20),
                "Chika Eze", null, null));
        assertStatus(HttpStatus.CONFLICT, () -> enforcement.step(issued.id(), EnforcementStage.REMINDER, null), "periods have not ended");

        // The payer objects within the period
        asPayer(payer);
        adjustments.objectAsPayer(issued.noticeNumber(), new ObjectionRequest("The land was sold to another person in 2024", null));
        asStaff();
        backdateService(issued.id(), 45);
        assertStatus(HttpStatus.CONFLICT, () -> enforcement.step(issued.id(), EnforcementStage.REMINDER, null), "objection");

        asSuperAdmin(superAdmin);
        Long objectionId = notices.get(issued.id()).objections().get(0).id();
        assertStatus(HttpStatus.BAD_REQUEST, () -> adjustments.decideObjection(issued.id(), objectionId, ObjectionStatus.DISMISSED, ""));
        adjustments.decideObjection(issued.id(), objectionId, ObjectionStatus.DISMISSED, "The register shows the payer as holder");

        asStaff();
        enforcement.step(issued.id(), EnforcementStage.REMINDER, "Called the payer");
        DemandNoticeResponse finalNotice = enforcement.step(issued.id(), EnforcementStage.FINAL_NOTICE, null);
        assertEquals(LocalDate.now().plusDays(14), finalNoticeDeadline(issued.id()));
        assertFalse(finalNotice.actions().contains("SEND_FINAL_NOTICE"));
        assertThrows(AccessDeniedException.class, () -> enforcement.authorise(issued.id(), "Refer to the legal unit"));

        asSuperAdmin(superAdmin);
        assertStatus(HttpStatus.CONFLICT, () -> enforcement.authorise(issued.id(), "Refer to the legal unit"), "final notice gives");
        DemandNotice notice = noticeRepository.findById(issued.id()).orElseThrow();
        notice.setFinalNoticeDeadline(LocalDate.now().minusDays(1));
        assertEquals(EnforcementStage.ENFORCEMENT, enforcement.authorise(issued.id(), "Referred to the legal unit for recovery").enforcementStage());
    }

    @Test
    void anObjectionAfterThePeriodIsRefusedAndAnUpheldOneBlocksEnforcement() {
        DemandNoticeResponse issued = approvedAndIssued(request(DemandNoticeType.STANDARD, line(lands, groundRent, "40000")));
        backdateIssue(issued.id(), 90);
        asStaff();
        notices.recordService(issued.id(), new ServiceRequest(ServiceMethod.PERSONAL, LocalDateTime.now().minusDays(80), "Chika Eze", null, null));

        asPayer(payer);
        assertStatus(HttpStatus.CONFLICT, () -> adjustments.objectAsPayer(issued.noticeNumber(),
                new ObjectionRequest("The land was sold to another person in 2024", null)), "period for objecting");

        // A letter that reached the office in time is still recorded
        asStaff();
        adjustments.recordObjection(issued.id(), new ObjectionRequest("Letter: the land was sold to another person",
                LocalDate.now().minusDays(70)));
        asSuperAdmin(superAdmin);
        Long objectionId = notices.get(issued.id()).objections().get(0).id();
        adjustments.decideObjection(issued.id(), objectionId, ObjectionStatus.UPHELD, "The sale is registered; revise the notice");
        asStaff();
        assertStatus(HttpStatus.CONFLICT, () -> enforcement.step(issued.id(), EnforcementStage.REMINDER, null), "upheld");
    }

    // --- the payer's view ---

    @Test
    void payersSeeOnlyTheirOwnIssuedNotices() {
        Long draft = notices.create(request(DemandNoticeType.STANDARD, line(health, hospitalLevy, "100000"))).id();
        DemandNoticeResponse issued = approvedAndIssued(request(DemandNoticeType.STANDARD, line(lands, groundRent, "40000")));

        asPayer(payer);
        assertEquals(1, notices.mine(PageRequest.of(0, 10)).getTotalElements(), "drafts are never shown to payers");
        DemandNoticeResponse mine = notices.mine(issued.noticeNumber());
        assertEquals(List.of("PAY", "OBJECT"), mine.actions());
        assertNull(mine.notes());
        assertNull(mine.documentSha256());

        asPayer(stranger);
        assertStatus(HttpStatus.NOT_FOUND, () -> notices.mine(issued.noticeNumber()));
        assertStatus(HttpStatus.NOT_FOUND, () -> notices.myDocument(issued.noticeNumber()));
        assertNotNull(draft);
    }

    // --- helpers ---

    private DemandNoticeResponse approvedAndIssued(DemandNoticeRequest request) {
        asStaff();
        Long id = notices.create(request).id();
        notices.submit(id);
        asSuperAdmin(superAdmin);
        notices.approve(id, null);
        asStaff();
        return notices.issue(id);
    }

    private void backdateIssue(Long id, int days) {
        noticeRepository.findById(id).orElseThrow().setIssuedAt(LocalDateTime.now().minusDays(days));
    }

    private void backdateService(Long id, int days) {
        DemandNotice notice = noticeRepository.findById(id).orElseThrow();
        LocalDate served = LocalDate.now().minusDays(days);
        notice.setServedAt(served.atStartOfDay());
        notice.setDueDate(served.plusDays(30));
        notice.setObjectionDeadline(served.plusDays(30));
    }

    private LocalDate finalNoticeDeadline(Long id) {
        return noticeRepository.findById(id).orElseThrow().getFinalNoticeDeadline();
    }

    private Payment payment(String reference, String noticeNumber, String amount) {
        return persist(Payment.builder().reference(reference).trackingReference(noticeNumber).serviceType(ServiceType.DEMAND_NOTICE)
                .user(payer).amount(new BigDecimal(amount)).currency("NGN").status(TransactionStatus.SUCCESS)
                .paidAt(LocalDateTime.now()).build());
    }

    private DemandNoticeRequest request(DemandNoticeType type, DemandNoticeLineRequest... lines) {
        return new DemandNoticeRequest(payer.getId(), null, type, null, "internal", List.of(lines));
    }

    private static DemandNoticeLineRequest line(mdaModel mda, RevenueHead head, String principal) {
        return new DemandNoticeLineRequest(mda.getId(), head.getId(), null, "Revenue Administration Law 2020, s.12",
                LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31), new BigDecimal(principal), null, null);
    }

    private User user(String email, String first, String last) {
        User user = new User();
        user.setEmail(email);
        user.setFirstName(first);
        user.setLastName(last);
        user.setAddress("12 Aba Road");
        user.setCity("Umuahia");
        user.setCreatedAt(LocalDateTime.now());
        return persist(user);
    }

    private <T> T persist(T entity) {
        em.persist(entity);
        em.flush();
        return entity;
    }

    private void asStaff() {
        login(staff, "ROLE_STAFF", "DN_R", "DN_W");
    }

    private void asSuperAdmin(User user) {
        login(user, "ROLE_SUPERADMIN");
    }

    private void asPayer(User user) {
        login(user, "ROLE_USER");
    }

    private static void login(User user, String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(user.getEmail(), null, authorities));
    }

    private static void assertStatus(HttpStatus status, org.junit.jupiter.api.function.Executable call, String... messagePart) {
        ApiException e = assertThrows(ApiException.class, call);
        assertEquals(status, e.getStatus(), e.getMessage());
        for (String part : messagePart) {
            assertTrue(e.getMessage().contains(part), e.getMessage());
        }
    }
}
