package com.automation.core.inspection;

import com.automation.core.education.model.SchoolRegistration;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.tracking.enums.ApplicationStatus;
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
        loginAs("ROLE_STAFF");
        assertThrows(AccessDeniedException.class,
                () -> workflow.changeStatus(inspection(PaymentStatus.PAID, Status.REVIEWED), Status.APPROVED, "o", "c"));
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
