package com.automation.core.transport;

import com.automation.core.settings.service.SignatoryService;
import com.automation.core.global.service.ServiceImpl.ApplicationNotificationService;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.permit.service.PermitRegistryService;
import com.automation.core.tracking.repository.ApplicationTrackingHistoryRepository;
import com.automation.core.tracking.repository.ApplicationTrackingRepository;
import com.automation.core.tracking.service.ApplicationTrackingService;
import com.automation.core.transport.enums.VehicleCategory;
import com.automation.core.transport.model.CommercialVehicleLicence;
import com.automation.util.FileStorageUtil;
import com.automation.util.enums.Status;
import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** What final approval does to a commercial vehicle licence, through the shared workflow. */
@ExtendWith(MockitoExtension.class)
class VehicleLicenceApprovalTest {

    @Mock InspectionRepository inspectionRepository;
    @Mock ApplicationTrackingRepository trackingRepository;
    @Mock ApplicationTrackingHistoryRepository historyRepository;
    @Mock ApplicationTrackingService trackingService;
    @Mock FileStorageUtil fileStorageUtil;
    @Mock PermitRegistryService permitRegistry;
    @Mock SignatoryService signatories;
    @Mock ApplicationNotificationService notificationService;
    @Mock com.automation.core.approval.service.ApprovalStepService approvalSteps;
    @InjectMocks ApplicationWorkflowService workflow;

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void approvalNumbersTheLicenceSetsItsExpiryAndIssuesTheLicencePdf() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("sa", "p", "ROLE_SUPERADMIN"));
        CommercialVehicleLicence licence = CommercialVehicleLicence.builder().id(12L).ownerName("Chidi Okafor")
                .vehicleCategory(VehicleCategory.BUS).plateNumber("ABC123XY").chassisNumber("JTF123").make("Toyota")
                .model("Hiace").yearOfManufacture(2016).route("Aba - Umuahia").status(Status.REVIEWED).build();
        Inspection inspection = new Inspection();
        inspection.setId(3L);
        inspection.setStatus(Status.REVIEWED);
        inspection.setPaymentStatus(PaymentStatus.PAID);
        inspection.setTrackingReference("TRK-CVL");
        inspection.setCommercialVehicleLicence(licence);
        when(fileStorageUtil.store(any(), anyString())).thenReturn("/uploads/permit_3.pdf");

        workflow.changeStatus(inspection, Status.APPROVED, "sa@x.ng", "All in order");

        assertEquals(Status.APPROVED, licence.getStatus());
        assertEquals("MOT-CVL-000012", licence.getLicenceNumber());
        assertEquals(LocalDate.now(), licence.getApprovalDate());
        assertTrue(licence.getExpiresAt().isAfter(LocalDateTime.now().plusMonths(11)));
        assertTrue(licence.getExpiresAt().isBefore(LocalDateTime.now().plusMonths(13)));
        assertEquals("/uploads/permit_3.pdf", licence.getPermitUrl());

        ArgumentCaptor<byte[]> pdf = ArgumentCaptor.forClass(byte[].class);
        verify(fileStorageUtil).store(pdf.capture(), anyString());
        String text = PdfTextExtractor.getTextFromPage(new PdfReader(pdf.getValue()), 1);
        for (String expected : new String[]{"TRANSPORTATION", "COMMERCIAL VEHICLE LICENCE", "Chidi Okafor", "MOT-CVL-000012",
                "ABC123XY", "TRK-CVL", "Aba - Umuahia"}) {
            assertTrue(text.contains(expected), expected + " missing from: " + text);
        }
    }

    @Test
    void aRenewalKeepsTheLicenceNumberAndARejectionRecordsItsDate() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("o", "p", "ROLE_STAFF", "INSP_W"));
        CommercialVehicleLicence licence = CommercialVehicleLicence.builder().id(12L).licenceNumber("MOT-CVL-000012")
                .status(Status.PENDING).build();
        Inspection inspection = new Inspection();
        inspection.setStatus(Status.PENDING);
        inspection.setPaymentStatus(PaymentStatus.PAID);
        inspection.setCommercialVehicleLicence(licence);

        workflow.changeStatus(inspection, Status.REJECTED, "officer", "Insurance expired");

        assertEquals(Status.REJECTED, licence.getStatus());
        assertEquals("Insurance expired", licence.getComment());
        assertEquals(LocalDate.now(), licence.getRejectionDate());
        assertEquals("MOT-CVL-000012", licence.getLicenceNumber());
        verifyNoInteractions(fileStorageUtil);
    }
}
