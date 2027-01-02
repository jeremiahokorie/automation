package com.automation.core.inspection;

import com.automation.core.settings.service.SignatoryService;
import com.automation.core.education.model.SchoolRegistration;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.global.service.ServiceImpl.ApplicationNotificationService;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.permit.enums.PermitAction;
import com.automation.core.permit.enums.PermitStatus;
import com.automation.core.permit.service.PermitRegistryService;
import com.automation.util.PermitUtil;
import org.springframework.core.io.ByteArrayResource;
import com.automation.core.tracking.enums.ApplicationStatus;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.tracking.model.ApplicationTracking;
import com.automation.core.tracking.model.ApplicationTrackingHistory;
import com.automation.core.tracking.repository.ApplicationTrackingHistoryRepository;
import com.automation.core.tracking.repository.ApplicationTrackingRepository;
import com.automation.core.tracking.service.ApplicationTrackingService;
import com.automation.util.FileStorageUtil;
import com.automation.util.enums.Status;
import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ApplicationWorkflowServiceTest {

    @Mock
    private InspectionRepository inspectionRepository;
    @Mock
    private ApplicationTrackingRepository trackingRepository;
    @Mock
    private ApplicationTrackingHistoryRepository historyRepository;
    @Mock
    private ApplicationTrackingService trackingService;
    @Mock
    private FileStorageUtil fileStorageUtil;
    @Mock
    private PermitRegistryService permitRegistry;
    @Mock
    private ApplicationNotificationService notificationService;
    @Mock
    private SignatoryService signatories;
    @Mock com.automation.core.approval.service.ApprovalStepService approvalSteps;
    @InjectMocks
    private ApplicationWorkflowService workflow;

    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void unpaidApplicationCannotBeProcessedByAnyone() {
        loginAs("ROLE_SUPERADMIN");
        for (Status status : new Status[]{Status.UNDER_REVIEW, Status.REVIEWED, Status.REJECTED, Status.APPROVED}) {
            ApiException e = assertThrows(ApiException.class,
                    () -> workflow.changeStatus(inspection(PaymentStatus.UNPAID, Status.REVIEWED), status, "o", "c"));
            assertEquals(HttpStatus.PAYMENT_REQUIRED, e.getStatus());
        }
        verifyNoInteractions(inspectionRepository);
    }

    @Test
    void onlySuperAdminCanApprove() {
        for (String officer : new String[]{"ROLE_STAFF", "INSP_A", "INSP_W", "ROLE_ADMIN"}) {
            loginAs(officer);
            AccessDeniedException e = assertThrows(AccessDeniedException.class,
                    () -> workflow.changeStatus(inspection(PaymentStatus.PAID, Status.REVIEWED), Status.APPROVED, "o", "c"));
            assertEquals("Only a super admin can give final approval", e.getMessage());
        }
        verifyNoInteractions(inspectionRepository);
    }

    @Test
    void approvalRequiresAnOfficerReview() {
        loginAs("ROLE_SUPERADMIN");
        ApiException e = assertThrows(ApiException.class,
                () -> workflow.changeStatus(inspection(PaymentStatus.PAID, Status.PENDING), Status.APPROVED, "o", "c"));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
    }

    @Test
    void officerCanReviewPaidAndPrePaymentEraApplications() {
        loginAs("ROLE_STAFF");
        for (PaymentStatus payment : new PaymentStatus[]{PaymentStatus.PAID, null}) {
            Inspection inspection = inspection(payment, Status.PENDING);
            workflow.changeStatus(inspection, Status.REVIEWED, "Officer", "Fine");
            assertEquals(Status.REVIEWED, inspection.getStatus());
            verify(inspectionRepository).save(inspection);
            clearInvocations(inspectionRepository);
        }
    }

    @Test
    void missingPermitFileIsRebuiltWithItsOriginalIssueDate() throws Exception {
        User user = new User();
        ApplicationTracking tracking = ApplicationTracking.builder().id(5L).trackingReference("TRK-1")
                .serviceId("SCHOOL_REG").applicationId(9L).permitUrl("/uploads/gone.pdf").build();
        Inspection inspection = inspection(PaymentStatus.PAID, Status.APPROVED);
        inspection.setSchoolRegistration(new SchoolRegistration());
        when(trackingService.getApprovedApplication("TRK-1", user)).thenReturn(tracking);
        when(fileStorageUtil.find("/uploads/gone.pdf")).thenReturn(Optional.empty());
        when(inspectionRepository.findByTrackingReference("TRK-1")).thenReturn(Optional.empty());
        when(inspectionRepository.findFirstBySchoolRegistrationIdOrderByIdDesc(9L)).thenReturn(Optional.of(inspection));
        when(historyRepository.findByTrackingIdOrderByCreatedAtAsc(5L)).thenReturn(List.of(ApplicationTrackingHistory.builder()
                .status(ApplicationStatus.APPROVED).createdAt(LocalDateTime.of(2025, 3, 4, 10, 0)).build()));

        byte[] pdf = workflow.getPermit("TRK-1", user).getContentAsByteArray();

        String text = PdfTextExtractor.getTextFromPage(new PdfReader(pdf), 1);
        assertTrue(text.contains("TRK-1") && text.contains("04 March 2025"), text);
    }

    @Test
    void finalApprovalIssuesAnActivePermitAndEmailsTheOwner() {
        loginAs("ROLE_SUPERADMIN");
        User owner = new User();
        owner.setEmail("owner@x.ng");
        ApplicationTracking tracking = ApplicationTracking.builder().id(5L).trackingReference("TRK-9").user(owner)
                .serviceId("SCHOOL_REG").applicationId(9L).build();
        Inspection inspection = inspection(PaymentStatus.PAID, Status.REVIEWED);
        inspection.setTrackingReference("TRK-9");
        inspection.setApplicantName("Unity Academy");
        inspection.setSchoolRegistration(new SchoolRegistration());
        when(trackingRepository.findByTrackingReference("TRK-9")).thenReturn(Optional.of(tracking));

        workflow.changeStatus(inspection, Status.APPROVED, "sa@x.ng", "Licence issued");

        verify(permitRegistry).recordIssued(tracking);
        verify(notificationService).sendPermitEmail("owner@x.ng", "Unity Academy", "School Registration", "TRK-9",
                PermitAction.ISSUED, null);
    }

    @Test
    void otherStatusChangesSendNoPermitEmail() {
        loginAs("INSP_W");
        Inspection inspection = inspection(PaymentStatus.PAID, Status.PENDING);
        inspection.setTrackingReference("TRK-9");
        when(trackingRepository.findByTrackingReference("TRK-9")).thenReturn(Optional.of(
                ApplicationTracking.builder().trackingReference("TRK-9").serviceId("SCHOOL_REG").build()));

        workflow.changeStatus(inspection, Status.REVIEWED, "o", "ok");

        verifyNoInteractions(permitRegistry, notificationService);
    }

    @Test
    void applicantCannotDownloadASuspendedOrRevokedPermit() {
        loginAs("ROLE_USER");
        User owner = new User();
        for (PermitStatus status : new PermitStatus[]{PermitStatus.SUSPENDED, PermitStatus.REVOKED}) {
            ApplicationTracking tracking = ApplicationTracking.builder().id(5L).trackingReference("TRK-1")
                    .serviceId("SCHOOL_REG").permitStatus(status).build();
            when(trackingService.getApprovedApplication("TRK-1", owner)).thenReturn(tracking);

            AccessDeniedException e = assertThrows(AccessDeniedException.class, () -> workflow.getPermit("TRK-1", owner));
            assertEquals("This permit has been " + status.name().toLowerCase(), e.getMessage());
        }
        verifyNoInteractions(fileStorageUtil);
    }

    @Test
    void staffStillGetASuspendedPermitMarkedAsSuch() throws Exception {
        byte[] original = PermitUtil.generateLicence("ABIA STATE MINISTRY OF EDUCATION", "SCHOOL REGISTRATION LICENCE",
                new java.util.LinkedHashMap<>(java.util.Map.of("Reference:", "TRK-1")), java.time.LocalDate.of(2026, 1, 10));
        User staff = new User();
        for (String authority : new String[]{"ROLE_SUPERADMIN", "INSP_R"}) {
            loginAs(authority);
            ApplicationTracking tracking = ApplicationTracking.builder().id(5L).trackingReference("TRK-1")
                    .serviceId("SCHOOL_REG").permitUrl("/uploads/p.pdf").permitStatus(PermitStatus.SUSPENDED).build();
            when(trackingService.getApprovedApplication("TRK-1", staff)).thenReturn(tracking);
            when(fileStorageUtil.find("/uploads/p.pdf")).thenReturn(Optional.of(new ByteArrayResource(original)));

            String text = PdfTextExtractor.getTextFromPage(new PdfReader(workflow.getPermit("TRK-1", staff).getContentAsByteArray()), 1);
            assertTrue(text.contains("SUSPENDED") && text.contains("TRK-1"), text);
        }
    }

    @Test
    void activePermitIsServedUnchanged() throws Exception {
        loginAs("ROLE_USER");
        User owner = new User();
        ByteArrayResource stored = new ByteArrayResource(new byte[]{1, 2, 3});
        when(trackingService.getApprovedApplication("TRK-1", owner)).thenReturn(ApplicationTracking.builder()
                .trackingReference("TRK-1").permitUrl("/uploads/p.pdf").permitStatus(PermitStatus.ACTIVE).build());
        when(fileStorageUtil.find("/uploads/p.pdf")).thenReturn(Optional.of(stored));

        assertSame(stored, workflow.getPermit("TRK-1", owner));
    }

    // --- old per-service download endpoints (GET /business/{n}/permit, /api/environment/{id}/permit) ---

    @Test
    void latestPermitOfARenewedBusinessFollowsTheTrackingRules() {
        loginAs("ROLE_USER");
        User owner = new User();
        ApplicationTracking renewal = ApplicationTracking.builder().id(6L).trackingReference("TRK-RENEW")
                .serviceId("COMMERCE_BUSINESS_RENEWAL").applicationId(9L).permitStatus(PermitStatus.REVOKED).build();
        when(trackingRepository.findFirstByServiceIdInAndApplicationIdAndCurrentStatusOrderByCreatedAtDesc(
                List.of("COMMERCE_BUSINESS", "COMMERCE_BUSINESS_RENEWAL"), 9L, ApplicationStatus.APPROVED))
                .thenReturn(Optional.of(renewal));
        when(trackingService.getApprovedApplication("TRK-RENEW", owner)).thenReturn(renewal);

        AccessDeniedException e = assertThrows(AccessDeniedException.class, () -> workflow.getLatestPermit(
                ServiceType.COMMERCE_BUSINESS, ServiceType.COMMERCE_BUSINESS_RENEWAL, 9L, "/uploads/old.pdf", owner));
        assertEquals("This permit has been revoked", e.getMessage());
        // The stored file of the original registration is not served instead
        verifyNoInteractions(fileStorageUtil);
    }

    @Test
    void latestActivePermitIsServedFromItsTrackingRecord() {
        loginAs("ROLE_USER");
        User owner = new User();
        ByteArrayResource stored = new ByteArrayResource(new byte[]{1});
        ApplicationTracking tracking = ApplicationTracking.builder().id(5L).trackingReference("TRK-ENV")
                .serviceId("BASEPA_ENV").applicationId(3L).permitUrl("/uploads/env.pdf").build();
        when(trackingRepository.findFirstByServiceIdInAndApplicationIdAndCurrentStatusOrderByCreatedAtDesc(
                List.of("BASEPA_ENV", "BASEPA_ENV_RENEWAL"), 3L, ApplicationStatus.APPROVED)).thenReturn(Optional.of(tracking));
        when(trackingService.getApprovedApplication("TRK-ENV", owner)).thenReturn(tracking);
        when(fileStorageUtil.find("/uploads/env.pdf")).thenReturn(Optional.of(stored));

        assertSame(stored, workflow.getLatestPermit(ServiceType.BASEPA_ENV, ServiceType.BASEPA_ENV_RENEWAL, 3L, null, owner));
    }

    @Test
    void approvalFromBeforeTrackingIsServedFromItsStoredFile() {
        ByteArrayResource stored = new ByteArrayResource(new byte[]{1});
        when(trackingRepository.findFirstByServiceIdInAndApplicationIdAndCurrentStatusOrderByCreatedAtDesc(any(), any(), any()))
                .thenReturn(Optional.empty());
        when(fileStorageUtil.load("/uploads/legacy.pdf")).thenReturn(stored);

        assertSame(stored, workflow.getLatestPermit(ServiceType.BASEPA_ENV, ServiceType.BASEPA_ENV_RENEWAL, 3L,
                "/uploads/legacy.pdf", new User()));
    }

    @Test
    void noApprovedPermitIsNotFound() {
        when(trackingRepository.findFirstByServiceIdInAndApplicationIdAndCurrentStatusOrderByCreatedAtDesc(any(), any(), any()))
                .thenReturn(Optional.empty());

        assertThrows(com.automation.core.global.exception.ResourceNotFoundException.class, () -> workflow.getLatestPermit(
                ServiceType.COMMERCE_BUSINESS, ServiceType.COMMERCE_BUSINESS_RENEWAL, 9L, null, new User()));
        verifyNoInteractions(fileStorageUtil);
    }

    private static Inspection inspection(PaymentStatus payment, Status status) {
        Inspection inspection = new Inspection();
        inspection.setPaymentStatus(payment);
        inspection.setStatus(status);
        return inspection;
    }

    private static void loginAs(String authority) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p", authority));
    }
}
