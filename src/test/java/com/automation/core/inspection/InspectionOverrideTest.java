package com.automation.core.inspection;

import com.automation.core.settings.service.SignatoryService;
import com.automation.core.basepa.repository.EnvironmentRepository;
import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.declaration.model.IndemnityDeclaration;
import com.automation.core.education.model.SchoolRegistration;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.global.service.ServiceImpl.ApplicationNotificationService;
import com.automation.core.inspection.dto.request.OverrideRequest;
import com.automation.core.inspection.dto.response.InspectionResponse;
import com.automation.core.inspection.dto.response.PendingApprovalSummary;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.inspection.service.InspectionServiceImpl.InspectionServiceImpl;
import com.automation.core.inspection.service.PendingApproval;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.permit.enums.PermitAction;
import com.automation.core.permit.service.PermitRegistryService;
import com.automation.core.payment.service.FeeService;
import com.automation.core.settings.service.SettingsEditor;
import com.automation.core.tracking.enums.ApplicationStatus;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.tracking.model.ApplicationTracking;
import com.automation.core.tracking.repository.ApplicationTrackingHistoryRepository;
import com.automation.core.tracking.repository.ApplicationTrackingRepository;
import com.automation.core.tracking.service.ApplicationTrackingService;
import com.automation.util.FileStorageUtil;
import com.automation.util.enums.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** The global admin's override, the rule for pending approval, and when each stage began. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class InspectionOverrideTest {

    static final String REASON = "Inspected in person, every document is in order";
    static final String[] GLOBAL_ADMIN = {"ROLE_GLOBALADMIN", "ROLE_SUPERADMIN"};

    @Mock InspectionRepository inspectionRepository;
    @Mock ApplicationTrackingRepository trackingRepository;
    @Mock ApplicationTrackingHistoryRepository historyRepository;
    @Mock ApplicationTrackingService trackingService;
    @Mock ApplicationNotificationService notificationService;
    @Mock FeeService feeService;
    @Mock FileStorageUtil fileStorageUtil;
    @Mock BusinessRepository businessRepository;
    @Mock EnvironmentRepository environmentRepository;
    @Mock PermitRegistryService permitRegistry;
    @Mock SignatoryService signatories;
    @Mock SettingsEditor editor;
    @Mock com.automation.core.approval.service.ApprovalStepService approvalSteps;
    @InjectMocks ApplicationWorkflowService workflow;

    InspectionServiceImpl service;
    ApplicationTracking tracking;
    SchoolRegistration school;

    @BeforeEach
    void setUp() throws Exception {
        service = new InspectionServiceImpl(inspectionRepository, workflow, editor);
        when(editor.displayName()).thenReturn("Grace Admin");
        User owner = new User();
        owner.setEmail("owner@x.ng");
        tracking = ApplicationTracking.builder().id(5L).trackingReference("TRK-9").user(owner)
                .serviceId("SCHOOL_REG").applicationId(9L).build();
        when(trackingRepository.findByTrackingReference("TRK-9")).thenReturn(Optional.of(tracking));
        when(fileStorageUtil.store(any(), anyString())).thenReturn("/uploads/permit.pdf");
        school = new SchoolRegistration();
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    // --- approving and rejecting ---

    @Test
    void globalAdminApprovesAPaidPendingApplicationInOneStep() throws Exception {
        loginAs(GLOBAL_ADMIN);
        Inspection inspection = application(7L, PaymentStatus.PAID, Status.PENDING);

        InspectionResponse response = service.override(7L, new OverrideRequest("APPROVED", "  " + REASON + " "));

        assertEquals(Status.APPROVED, inspection.getStatus());
        assertEquals(Status.APPROVED, school.getStatus());
        assertEquals("/uploads/permit.pdf", tracking.getPermitUrl());
        verify(fileStorageUtil).store(any(), anyString());
        verify(trackingService).updateStatus("TRK-9", ApplicationStatus.APPROVED, "OVERRIDE_APPROVED", "Grace Admin",
                "Override: " + REASON);
        verify(permitRegistry).recordIssued(tracking);
        verify(notificationService).sendPermitEmail("owner@x.ng", "Unity Academy", "School Registration", "TRK-9",
                PermitAction.ISSUED, null);
        verify(inspectionRepository).save(inspection);

        assertEquals("Grace Admin", inspection.getAssignedTo());
        assertEquals("Override: " + REASON, inspection.getNotes());
        assertTrue(response.isOverridden());
        assertEquals("Grace Admin", response.getOverriddenBy());
        assertEquals(REASON, response.getOverrideReason());
        assertNotNull(response.getOverriddenAt());
        assertEquals(Status.APPROVED, response.getStatus());
    }

    @Test
    void globalAdminRejectsAPaidApplicationUnderReview() {
        loginAs(GLOBAL_ADMIN);
        Inspection inspection = application(7L, PaymentStatus.PAID, Status.UNDER_REVIEW);

        InspectionResponse response = service.override(7L, new OverrideRequest("REJECTED", REASON));

        assertEquals(Status.REJECTED, inspection.getStatus());
        assertEquals(Status.REJECTED, response.getStatus());
        assertTrue(response.isOverridden());
        verify(trackingService).updateStatus("TRK-9", ApplicationStatus.REJECTED, "OVERRIDE_REJECTED", "Grace Admin",
                "Override: " + REASON);
        verifyNoInteractions(fileStorageUtil, permitRegistry);
        verify(notificationService, never()).sendPermitEmail(any(), any(), any(), any(), any(), any());
    }

    @Test
    void everyUndecidedStatusCanBeOverridden() {
        loginAs(GLOBAL_ADMIN);
        for (Status status : PendingApproval.UNDECIDED) {
            for (PaymentStatus payment : new PaymentStatus[]{PaymentStatus.PAID, null}) {
                Inspection inspection = application(7L, payment, status);
                service.override(7L, new OverrideRequest("APPROVED", REASON));
                assertEquals(Status.APPROVED, inspection.getStatus(), status + " / " + payment);
            }
        }
    }

    // --- refusals ---

    @Test
    void onlyAGlobalAdminMayOverride() {
        for (String[] authorities : new String[][]{{"ROLE_SUPERADMIN"}, {"ROLE_STAFF", "INSP_W", "INSP_A", "INSP_R"}}) {
            loginAs(authorities);
            Inspection inspection = application(7L, PaymentStatus.PAID, Status.REVIEWED);
            AccessDeniedException e = assertThrows(AccessDeniedException.class,
                    () -> service.override(7L, new OverrideRequest("APPROVED", REASON)));
            assertEquals("Only a global admin can see or override applications pending approval", e.getMessage());
            // The workflow refuses too, whoever calls it
            assertThrows(AccessDeniedException.class, () -> workflow.override(inspection, Status.APPROVED, "x", REASON));
            assertEquals(Status.REVIEWED, inspection.getStatus());
        }
        verifyNoInteractions(trackingService, fileStorageUtil);
        verify(inspectionRepository, never()).save(any());
    }

    @Test
    void anUnpaidApplicationCannotBeOverridden() {
        loginAs(GLOBAL_ADMIN);
        Inspection inspection = application(7L, PaymentStatus.UNPAID, Status.PENDING);
        assertRefused(HttpStatus.PAYMENT_REQUIRED, "This request has not been paid for, so it cannot be authorised or overridden",
                () -> service.override(7L, new OverrideRequest("APPROVED", REASON)));
        assertEquals(Status.PENDING, inspection.getStatus());
        assertNull(inspection.getOverriddenAt());
    }

    @Test
    void aDecidedApplicationCannotBeOverridden() {
        loginAs(GLOBAL_ADMIN);
        for (Status decided : new Status[]{Status.APPROVED, Status.REJECTED, Status.CANCELLED}) {
            application(7L, PaymentStatus.PAID, decided);
            assertRefused(HttpStatus.CONFLICT, "This application has already been decided",
                    () -> service.override(7L, new OverrideRequest("REJECTED", REASON)));
        }
        verifyNoInteractions(trackingService);
    }

    @Test
    void theReasonAndDecisionAreChecked() {
        loginAs(GLOBAL_ADMIN);
        application(7L, PaymentStatus.PAID, Status.PENDING);
        assertRefused(HttpStatus.BAD_REQUEST, "Give the reason for overriding",
                () -> service.override(7L, new OverrideRequest("APPROVED", null)));
        assertRefused(HttpStatus.BAD_REQUEST, "Give the reason for overriding",
                () -> service.override(7L, new OverrideRequest("APPROVED", "   ")));
        assertRefused(HttpStatus.BAD_REQUEST, "Give the reason for overriding in at least 10 characters",
                () -> service.override(7L, new OverrideRequest("APPROVED", "Too short")));
        assertRefused(HttpStatus.BAD_REQUEST, "The reason must be 500 characters or fewer",
                () -> service.override(7L, new OverrideRequest("APPROVED", "x".repeat(501))));
        for (String decision : new String[]{null, "", "REVIEWED", "PENDING", "maybe"}) {
            assertRefused(HttpStatus.BAD_REQUEST, "The decision must be APPROVED or REJECTED",
                    () -> service.override(7L, new OverrideRequest(decision, REASON)));
        }
        verifyNoInteractions(trackingService);
    }

    @Test
    void anUnknownApplicationIsNotFound() {
        loginAs(GLOBAL_ADMIN);
        when(inspectionRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());
        assertRefused(HttpStatus.NOT_FOUND, "Application not found",
                () -> service.override(99L, new OverrideRequest("APPROVED", REASON)));
    }

    // --- normal decisions are unchanged ---

    @Test
    void normalApprovalStillNeedsAReviewForEveryoneIncludingTheGlobalAdmin() {
        for (String[] authorities : new String[][]{GLOBAL_ADMIN, {"ROLE_SUPERADMIN"}, {"INSP_W"}, {"INSP_A"}, {"ROLE_STAFF"}}) {
            loginAs(authorities);
            for (Status before : new Status[]{Status.PENDING, Status.UNDER_REVIEW}) {
                Inspection inspection = application(7L, PaymentStatus.PAID, before);
                RuntimeException e = assertThrows(RuntimeException.class,
                        () -> workflow.changeStatus(inspection, Status.APPROVED, "o", "c"));
                if (e instanceof ApiException api) {
                    assertEquals(HttpStatus.CONFLICT, api.getStatus());
                    assertEquals("An officer must review this application before it can be approved", api.getMessage());
                } else {
                    assertInstanceOf(AccessDeniedException.class, e);
                }
                assertEquals(before, inspection.getStatus());
                assertNull(inspection.getOverriddenAt());
            }
        }
        verifyNoInteractions(trackingService);
    }

    @Test
    void aNormalDecisionIsNotMarkedAsAnOverride() {
        loginAs("ROLE_SUPERADMIN");
        Inspection inspection = application(7L, PaymentStatus.PAID, Status.REVIEWED);
        workflow.changeStatus(inspection, Status.APPROVED, "sa@x.ng", "Licence issued");
        verify(trackingService).updateStatus("TRK-9", ApplicationStatus.APPROVED, "APPROVED", "sa@x.ng", "Licence issued");
        assertNull(inspection.getOverriddenAt());
    }

    // --- the list and the summary ---

    @Test
    void theListAndSummaryAskForTheRightStatusesAndRefuseOthers() {
        loginAs(GLOBAL_ADMIN);
        when(inspectionRepository.findPendingApproval(any(), any())).thenReturn(new PageImpl<>(List.of()));
        service.getPendingApproval(0, 20, null);
        verify(inspectionRepository).findPendingApproval(PendingApproval.UNDECIDED, PageRequest.of(0, 20));
        service.getPendingApproval(1, 5, "officer");
        verify(inspectionRepository).findPendingApproval(PendingApproval.WAITING_ON_OFFICER, PageRequest.of(1, 5));
        service.getPendingApproval(0, 20, "SUPERADMIN");
        verify(inspectionRepository).findPendingApproval(PendingApproval.WAITING_ON_SUPER_ADMIN, PageRequest.of(0, 20));
        assertRefused(HttpStatus.BAD_REQUEST, "waitingOn must be OFFICER or SUPERADMIN",
                () -> service.getPendingApproval(0, 20, "APPLICANT"));

        when(inspectionRepository.countPendingApproval(PendingApproval.WAITING_ON_OFFICER)).thenReturn(3L);
        when(inspectionRepository.countPendingApproval(PendingApproval.WAITING_ON_SUPER_ADMIN)).thenReturn(2L);
        assertEquals(new PendingApprovalSummary(5, 3, 2), service.getPendingApprovalSummary());

        for (String[] authorities : new String[][]{{"ROLE_SUPERADMIN"}, {"INSP_R", "INSP_W"}}) {
            loginAs(authorities);
            assertThrows(AccessDeniedException.class, () -> service.getPendingApproval(0, 20, null));
            assertThrows(AccessDeniedException.class, () -> service.getPendingApprovalSummary());
        }
    }

    @Test
    void pendingMeansPaidOrPrePaymentAndUndecided() {
        for (Status status : Status.values()) {
            for (PaymentStatus payment : new PaymentStatus[]{PaymentStatus.PAID, null, PaymentStatus.UNPAID}) {
                boolean expected = payment != PaymentStatus.UNPAID && PendingApproval.UNDECIDED.contains(status);
                assertEquals(expected, PendingApproval.isPendingApproval(application(1L, payment, status)), status + " / " + payment);
            }
        }
    }

    // --- stageEnteredAt ---

    @Test
    void stageEnteredAtIsSetWhenOpenedPaidAndOnEachStatusChange() throws Exception {
        loginAs(GLOBAL_ADMIN);
        User applicant = new User();
        applicant.setEmail("a@x.ng");
        when(trackingService.registerApplication(eq("SCHOOL_REG"), eq(9L), eq(applicant), any())).thenReturn("TRK-9");
        Inspection inspection = new Inspection();
        inspection.setSchoolRegistration(school);
        workflow.open(ServiceType.SCHOOL_REG, 9L, applicant, inspection, null,
                IndemnityDeclaration.accept("Registering a new primary school in the ward", true));
        assertNotNull(inspection.getStageEnteredAt());
        assertEquals(inspection.getCreatedAt(), inspection.getStageEnteredAt());

        LocalDateTime opened = inspection.getStageEnteredAt().minusHours(1);
        inspection.setStageEnteredAt(opened);
        tracking.setPaymentStatus(PaymentStatus.UNPAID);
        when(inspectionRepository.findByTrackingReference("TRK-9")).thenReturn(Optional.of(inspection));
        workflow.confirmPayment("TRK-9", "PAY-1");
        assertTrue(inspection.getStageEnteredAt().isAfter(opened));
        assertNull(inspection.getUpdatedAt());

        LocalDateTime paid = inspection.getStageEnteredAt().minusHours(1);
        inspection.setStageEnteredAt(paid);
        workflow.changeStatus(inspection, Status.UNDER_REVIEW, "Officer", "Looking at it");
        assertTrue(inspection.getStageEnteredAt().isAfter(paid));

        LocalDateTime reviewing = inspection.getStageEnteredAt().minusHours(1);
        inspection.setStageEnteredAt(reviewing);
        workflow.override(inspection, Status.APPROVED, "Grace Admin", REASON);
        assertTrue(inspection.getStageEnteredAt().isAfter(reviewing));
    }

    private Inspection application(Long id, PaymentStatus payment, Status status) {
        Inspection inspection = new Inspection();
        inspection.setId(id);
        inspection.setPaymentStatus(payment);
        inspection.setStatus(status);
        inspection.setTrackingReference("TRK-9");
        inspection.setApplicantName("Unity Academy");
        school = new SchoolRegistration();
        inspection.setSchoolRegistration(school);
        when(inspectionRepository.findByIdForUpdate(id)).thenReturn(Optional.of(inspection));
        return inspection;
    }

    private static void assertRefused(HttpStatus status, String message, Executable call) {
        ApiException e = assertThrows(ApiException.class, call);
        assertEquals(status, e.getStatus());
        assertEquals(message, e.getMessage());
    }

    private static void loginAs(String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p", authorities));
    }
}
