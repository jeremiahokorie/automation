package com.automation.core.inspection;

import com.automation.core.approval.dto.request.LevelDecisionRequest;
import com.automation.core.approval.dto.request.SaveApprovalChainRequest;
import com.automation.core.approval.enums.StepStatus;
import com.automation.core.approval.repository.ApplicationApprovalStepRepository;
import com.automation.core.approval.repository.ApprovalLevelRepository;
import com.automation.core.approval.service.ApplicationApprovalService;
import com.automation.core.approval.service.ApprovalChainService;
import com.automation.core.approval.service.ApprovalStepService;
import com.automation.core.basepa.repository.EnvironmentRepository;
import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.Permission;
import com.automation.core.global.model.Role;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.RoleRepository;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.global.service.ServiceImpl.ApplicationNotificationService;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.payment.service.FeeService;
import com.automation.core.permit.service.PermitRegistryService;
import com.automation.core.settings.service.SettingsEditor;
import com.automation.core.settings.service.SignatoryService;
import com.automation.core.tracking.model.ApplicationTracking;
import com.automation.core.tracking.repository.ApplicationTrackingHistoryRepository;
import com.automation.core.tracking.repository.ApplicationTrackingRepository;
import com.automation.core.tracking.service.ApplicationTrackingService;
import com.automation.util.FileStorageUtil;
import com.automation.util.enums.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Approval levels end to end: set by a global admin, activated one after another, then final approval. */
@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:levels;MODE=MySQL;NON_KEYWORDS=USER,VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ApprovalLevelsTest {

    @Configuration
    @EntityScan("com.automation")
    @EnableJpaRepositories(basePackageClasses = {InspectionRepository.class, ApprovalLevelRepository.class,
            UserRepository.class})
    static class Config {
    }

    @Autowired InspectionRepository inspections;
    @Autowired ApprovalLevelRepository levels;
    @Autowired ApplicationApprovalStepRepository steps;
    @Autowired RoleRepository roles;
    @Autowired UserRepository users;

    private ApplicationWorkflowService workflow;
    private ApplicationApprovalService approvals;
    private ApprovalChainService chains;
    private final ApplicationTrackingRepository tracking = mock(ApplicationTrackingRepository.class);
    private Inspection inspection;

    @BeforeEach
    void setUp() {
        SettingsEditor editor = mock(SettingsEditor.class);
        when(editor.displayName()).thenAnswer(i -> SecurityContextHolder.getContext().getAuthentication().getName());
        ApprovalStepService stepService = new ApprovalStepService(levels, steps);
        workflow = new ApplicationWorkflowService(inspections, tracking, mock(ApplicationTrackingHistoryRepository.class),
                mock(ApplicationTrackingService.class), mock(ApplicationNotificationService.class), mock(FeeService.class),
                mock(FileStorageUtil.class), mock(BusinessRepository.class), mock(EnvironmentRepository.class),
                mock(PermitRegistryService.class), mock(SignatoryService.class), stepService);
        approvals = new ApplicationApprovalService(inspections, steps, stepService, workflow, editor);
        chains = new ApprovalChainService(levels, roles, users, editor);

        Permission view = new Permission();
        view.setValue("INSP_R");
        view = persist(view);
        for (String value : List.of("DESK", "DIRECTOR")) {
            roles.save(Role.builder().name(value).value(value).permissions(new java.util.ArrayList<>(List.of(view))).build());
        }
        roles.save(Role.builder().name("Citizen").value("USER").permissions(new java.util.ArrayList<>()).build());

        User owner = new User();
        owner.setEmail("owner@x.ng");
        ApplicationTracking record = ApplicationTracking.builder().trackingReference("TRK-1").user(owner)
                .serviceId("HEALTH_FACILITY_REG").applicationId(1L).build();
        when(tracking.findByTrackingReference("TRK-1")).thenReturn(Optional.of(record));
        inspection = new Inspection();
        inspection.setTrackingReference("TRK-1");
        inspection.setStatus(Status.PENDING);
        inspection.setPaymentStatus(PaymentStatus.UNPAID);
        inspection = inspections.save(inspection);
    }

    @Autowired jakarta.persistence.EntityManager em;

    private Permission persist(Permission permission) {
        em.persist(permission);
        return permission;
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void levelsActivateInOrderAndThenASuperAdminGivesFinalApproval() {
        setChain("DESK", "DIRECTOR");
        pay();
        assertEquals(1, inspection.getApprovalCurrentLevel());

        signIn("director@x.ng", "ROLE_DIRECTOR", "INSP_R");
        assertTrue(approvals.mine(0, 20).isEmpty(), "level 2 is not active yet");
        assertThrows(AccessDeniedException.class, () -> decide(1, "APPROVED", null));

        signIn("desk@x.ng", "ROLE_DESK", "INSP_R");
        assertEquals(1, approvals.mine(0, 20).getTotalElements());
        assertTrue(approvals.progress(inspection.getId()).canAct());
        decide(1, "APPROVED", "Documents complete");
        assertEquals(Status.UNDER_REVIEW, inspection.getStatus());
        assertEquals(2, inspection.getApprovalCurrentLevel());
        assertTrue(approvals.mine(0, 20).isEmpty());

        signIn("super@x.ng", "ROLE_SUPERADMIN");
        assertConflict(() -> workflow.changeStatus(inspection, Status.APPROVED, "s", "c"));
        assertConflict(() -> workflow.changeStatus(inspection, Status.REVIEWED, "s", "c"));

        signIn("director@x.ng", "ROLE_DIRECTOR", "INSP_R");
        assertConflict(() -> decide(1, "APPROVED", null)); // a stale screen
        decide(2, "APPROVED", null);
        assertEquals(Status.REVIEWED, inspection.getStatus());
        assertNull(inspection.getApprovalCurrentLevel());
        assertThrows(AccessDeniedException.class, () -> workflow.changeStatus(inspection, Status.REJECTED, "d", "c"));

        signIn("super@x.ng", "ROLE_SUPERADMIN");
        workflow.changeStatus(inspection, Status.APPROVED, "Super", "Approved");
        assertEquals(Status.APPROVED, inspection.getStatus());
        assertEquals(List.of(StepStatus.APPROVED, StepStatus.APPROVED), stepStatuses());
    }

    @Test
    void onePersonCannotFillTwoLevelsAndTheApplicantCannotDecide() {
        setChain("DESK", "DIRECTOR");
        pay();
        signIn("owner@x.ng", "ROLE_DESK", "INSP_R");
        assertThrows(AccessDeniedException.class, () -> decide(1, "APPROVED", null));

        signIn("both@x.ng", "ROLE_DESK", "ROLE_DIRECTOR", "INSP_R");
        decide(1, "APPROVED", null);
        assertTrue(approvals.mine(0, 20).isEmpty());
        assertFalse(approvals.progress(inspection.getId()).canAct());
        assertConflict(() -> decide(2, "APPROVED", null));
    }

    @Test
    void rejectionAtALevelEndsTheChainAndNeedsAReason() {
        setChain("DESK", "DIRECTOR");
        pay();
        signIn("desk@x.ng", "ROLE_DESK", "INSP_R");
        assertThrows(ApiException.class, () -> decide(1, "REJECTED", "  "));
        decide(1, "REJECTED", "Premises not verified");

        assertEquals(Status.REJECTED, inspection.getStatus());
        assertNull(inspection.getApprovalCurrentLevel());
        assertEquals(List.of(StepStatus.REJECTED, StepStatus.SKIPPED), stepStatuses());
    }

    @Test
    void changingTheChainLeavesPaidApplicationsAloneAndNoChainKeepsTheOfficerReview() {
        pay();
        assertNull(inspection.getApprovalTotalLevels());
        setChain("DESK");
        signIn("officer@x.ng", "ROLE_STAFF", "INSP_W");
        workflow.changeStatus(inspection, Status.REVIEWED, "Officer", "Fine");
        assertEquals(Status.REVIEWED, inspection.getStatus());
    }

    @Test
    void onlyAGlobalAdminSetsLevelsAndOnlyWithRolesThatCanOpenApplications() {
        SaveApprovalChainRequest citizen = new SaveApprovalChainRequest(
                List.of(new SaveApprovalChainRequest.Level("Desk", "USER")));
        signIn("super@x.ng", "ROLE_SUPERADMIN");
        assertThrows(AccessDeniedException.class, () -> chains.save("HEALTH_FACILITY_REG", citizen));

        signIn("global@x.ng", "ROLE_GLOBALADMIN", "ROLE_SUPERADMIN");
        assertThrows(ApiException.class, () -> chains.save("HEALTH_FACILITY_REG", citizen));
        assertThrows(ApiException.class, () -> chains.save("DEMAND_NOTICE", new SaveApprovalChainRequest(List.of())));
        setChain("DESK", "DIRECTOR", "DESK", "DIRECTOR", "DESK");
        assertEquals(5, levels.findByServiceTypeOrderByLevelNoAsc("HEALTH_FACILITY_REG").size());
        setChain("DIRECTOR");
        assertEquals(1, levels.findByServiceTypeOrderByLevelNoAsc("HEALTH_FACILITY_REG").size());
    }

    private void setChain(String... roleValues) {
        signIn("global@x.ng", "ROLE_GLOBALADMIN", "ROLE_SUPERADMIN");
        chains.save("HEALTH_FACILITY_REG", new SaveApprovalChainRequest(java.util.Arrays.stream(roleValues)
                .map(value -> new SaveApprovalChainRequest.Level(value + " check", value)).toList()));
    }

    /** Through the real payment step, which is what activates level 1. */
    private void pay() {
        workflow.confirmPayment("TRK-1", "PAY-1");
        inspection = inspections.findByTrackingReference("TRK-1").orElseThrow();
    }

    private void decide(int level, String decision, String comment) {
        approvals.decide(inspection.getId(), new LevelDecisionRequest(level, decision, comment));
    }

    private List<StepStatus> stepStatuses() {
        return steps.findByInspectionIdOrderByLevelNoAsc(inspection.getId()).stream().map(s -> s.getStatus()).toList();
    }

    private static void assertConflict(org.junit.jupiter.api.function.Executable action) {
        assertEquals(409, assertThrows(ApiException.class, action).getStatus().value());
    }

    private static void signIn(String email, String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(email, null, authorities));
    }
}
