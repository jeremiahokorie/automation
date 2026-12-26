package com.automation.core.inspection;

import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.commerce.model.BusinessType;
import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.global.exception.GlobalExceptionHandler;
import com.automation.core.global.model.User;
import com.automation.core.inspection.controller.InspectionController;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.ApplicationReviewService;
import com.automation.core.inspection.service.InspectionService.InspectionService;
import com.automation.core.inspection.service.review.BusinessReviewMapper;
import com.automation.core.inspection.service.review.CustomaryLandReviewMapper;
import com.automation.core.inspection.service.review.StatutoryLandReviewMapper;
import com.automation.core.inspection.service.review.StoredFileReader;
import com.automation.core.lands.enums.LandDocumentOwner;
import com.automation.core.lands.model.CustomaryAllocationApplication;
import com.automation.core.lands.model.LandDocument;
import com.automation.core.lands.model.LandDocumentInfo;
import com.automation.core.lands.model.StatutoryAllocationApplication;
import com.automation.core.lands.repository.CustomaryAllocationRepository;
import com.automation.core.lands.repository.LandDocumentRepository;
import com.automation.core.lands.repository.StatutoryApplicationRepository;
import com.automation.core.lands.service.service.LandApplicationService;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.tracking.enums.ApplicationStatus;
import com.automation.core.tracking.model.ApplicationTracking;
import com.automation.core.tracking.model.ApplicationTrackingHistory;
import com.automation.core.tracking.repository.ApplicationTrackingHistoryRepository;
import com.automation.core.tracking.repository.ApplicationTrackingRepository;
import com.automation.util.enums.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** The review and document endpoints through the controller, behind method security, with the real mappers. */
@SpringJUnitConfig(ApplicationReviewEndpointTest.Config.class)
class ApplicationReviewEndpointTest {

    static final Path BASE;
    static final Path UPLOADS;
    static final Path SECRET;

    static {
        try {
            BASE = Files.createTempDirectory("review-test");
            UPLOADS = Files.createDirectories(BASE.resolve("uploads"));
            SECRET = Files.writeString(BASE.resolve("secret.txt"), "TOP-SECRET-CONTENT");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void uploads(DynamicPropertyRegistry registry) {
        registry.add("uploads.root", UPLOADS::toString);
    }

    @Configuration
    @EnableMethodSecurity
    @Import({InspectionController.class, ApplicationReviewService.class, BusinessReviewMapper.class,
            CustomaryLandReviewMapper.class, StatutoryLandReviewMapper.class, StoredFileReader.class})
    static class Config {
    }

    @MockitoBean InspectionService inspectionService;
    @MockitoBean InspectionRepository inspections;
    @MockitoBean ApplicationTrackingRepository trackings;
    @MockitoBean ApplicationTrackingHistoryRepository histories;
    @MockitoBean BusinessRepository businesses;
    @MockitoBean CustomaryAllocationRepository customary;
    @MockitoBean StatutoryApplicationRepository statutory;
    @MockitoBean LandDocumentRepository landDocuments;
    @MockitoBean LandApplicationService landApplications;

    @Autowired ApplicationContext context;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(context.getBean(InspectionController.class))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    // --- who may open it ---

    @Test
    void anOfficerGetsTheReviewOfABusinessRegistration() throws Exception {
        businessApplication();

        perform(get("/inspection/7/review"), "ROLE_STAFF", "INSP_R")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inspection.id").value(7))
                .andExpect(jsonPath("$.data.inspection.trackingReference").value("TRK-1"))
                .andExpect(jsonPath("$.data.serviceLabel").value("Business Registration"))
                .andExpect(jsonPath("$.data.applicant.name").value("Chika Eze"))
                .andExpect(jsonPath("$.data.applicant.email").value("chika@example.com"))
                .andExpect(jsonPath("$.data.applicant.phone").value("08031112222"))
                .andExpect(jsonPath("$.data.sections[0].title").value("Business information"))
                .andExpect(jsonPath("$.data.sections[0].fields[0].label").value("Business name"))
                .andExpect(jsonPath("$.data.sections[0].fields[0].value").value("Green Valley Ltd"))
                .andExpect(jsonPath("$.data.sections[0].fields[2].value").value("Retail"))
                .andExpect(jsonPath("$.data.sections[0].fields[3].value").value("2026-12-01"))
                .andExpect(jsonPath("$.data.sections[2].fields[0].value").value("Umuahia North"))
                .andExpect(jsonPath("$.data.sections[2].fields[1].value").value("Ibeku East I"))
                .andExpect(jsonPath("$.data.documents", hasSize(0)))
                .andExpect(jsonPath("$.data.history[0].stage").value("PAYMENT_CONFIRMED"))
                .andExpect(jsonPath("$.data.history[0].changedBy").value("System"))
                // Nothing about the account but name, email and phone; no payment URL
                .andExpect(content().string(not(containsString("password"))))
                .andExpect(content().string(not(containsString("$2a$10$hash"))))
                .andExpect(content().string(not(containsString("paystack"))));
    }

    @Test
    void aCitizenIsRefusedBothEndpoints() throws Exception {
        businessApplication();
        for (MockHttpServletRequestBuilder call : List.of(get("/inspection/7/review"), get("/inspection/7/documents/passportPhoto"))) {
            perform(call, "ROLE_USER").andExpect(status().isForbidden());
        }
        verifyNoInteractions(inspections, landApplications);
    }

    @Test
    void anUnknownApplicationIsNotFound() throws Exception {
        when(inspections.findById(99L)).thenReturn(Optional.empty());
        for (MockHttpServletRequestBuilder call : List.of(get("/inspection/99/review"), get("/inspection/99/documents/passportPhoto"))) {
            perform(call, "INSP_R").andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Application not found"));
        }
    }

    @Test
    void anInspectionWithNoApplicationShowsNoSectionsOrDocuments() throws Exception {
        Inspection standalone = new Inspection();
        standalone.setId(5L);
        standalone.setApplicantName("Walk-in");
        standalone.setSourceService("MANUAL");
        when(inspections.findById(5L)).thenReturn(Optional.of(standalone));

        perform(get("/inspection/5/review"), "INSP_R").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sections", hasSize(0)))
                .andExpect(jsonPath("$.data.documents", hasSize(0)))
                .andExpect(jsonPath("$.data.history", hasSize(0)))
                .andExpect(jsonPath("$.data.serviceLabel").value("MANUAL"))
                .andExpect(jsonPath("$.data.applicant.name").value("Walk-in"));
    }

    // --- documents ---

    @Test
    void aCustomaryApplicationListsItsDocuments() throws Exception {
        customaryApplication();

        perform(get("/inspection/8/review"), "INSP_R").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceLabel").value("Customary Land Allocation"))
                .andExpect(jsonPath("$.data.applicant.name").value("Ada Obi"))
                .andExpect(jsonPath("$.data.documents", hasSize(5)))
                .andExpect(jsonPath("$.data.documents[0].id").value("passportPhoto"))
                .andExpect(jsonPath("$.data.documents[0].label").value("Passport photograph"))
                .andExpect(jsonPath("$.data.documents[0].fileName").value("passport.png"))
                .andExpect(jsonPath("$.data.documents[0].contentType").value("image/png"))
                .andExpect(jsonPath("$.data.documents[0].size").value(4))
                .andExpect(jsonPath("$.data.documents[0].available").value(true))
                .andExpect(jsonPath("$.data.documents[1].id").value("taxClearance"))
                .andExpect(jsonPath("$.data.documents[1].available").value(false))
                .andExpect(jsonPath("$.data.documents[1].fileName").value(nullValue()))
                // The stored URL is not repeated: documents open through /inspection/{id}/documents/{documentId}
                .andExpect(content().string(not(containsString("/api/land/customary"))));
    }

    @Test
    void openingACustomaryDocumentReturnsItsBytes() throws Exception {
        customaryApplication();
        LandDocument document = new LandDocument();
        document.setFieldName("passportPhoto");
        document.setFileName("passport.png");
        document.setContentType("image/png");
        document.setContent(new byte[]{(byte) 0x89, 'P', 'N', 'G'});
        when(landApplications.getCustomaryDocument(3L, "passportPhoto")).thenReturn(document);

        perform(get("/inspection/8/documents/passportPhoto"), "INSP_R")
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(new byte[]{(byte) 0x89, 'P', 'N', 'G'}))
                .andExpect(header().string("Content-Disposition", containsString("inline")))
                .andExpect(header().string("Content-Disposition", containsString("passport.png")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "private, no-store"));
    }

    @Test
    void aDocumentThatWasNotUploadedIsNotFound() throws Exception {
        customaryApplication();
        for (String documentId : new String[]{"taxClearance", "notADocument"}) {
            perform(get("/inspection/8/documents/" + documentId), "INSP_R")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("This document was not uploaded"));
        }
        verify(landApplications, never()).getCustomaryDocument(any(), any());
    }

    @Test
    void aStoredDocumentWhoseContentIsGoneIsMissing() throws Exception {
        CustomaryAllocationApplication application = customaryApplication();
        application.setAffidavit("/api/land/customary/3/documents/affidavit"); // URL kept, content row gone

        perform(get("/inspection/8/documents/affidavit"), "INSP_R")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("The file for this document is missing"));
    }

    @Test
    void aStoredPathOutsideTheUploadDirectoryIsRefusedAndNeverRead() throws Exception {
        Path inside = Files.write(UPLOADS.resolve("receipt.pdf"), "%PDF-1.4 receipt".getBytes(StandardCharsets.US_ASCII));
        StatutoryAllocationApplication application = new StatutoryAllocationApplication();
        application.setId(4L);
        application.setFirstName("Bola");
        application.setPassportPhotos(SECRET.toString());                         // absolute, outside
        application.setTaxClearances(UPLOADS.resolve("../secret.txt").toString()); // escapes by ..
        application.setDeclarationOfAge("../secret.txt");                          // relative escape
        application.setFeeReceipt(inside.toString());
        application.setNaturalizationDoc("https://raw.githubusercontent.com/x/y/z.pdf");
        Inspection inspection = inspection(9L, null);
        inspection.setStatutoryAllocationApplication(application);
        when(inspections.findById(9L)).thenReturn(Optional.of(inspection));

        for (String documentId : new String[]{"passportPhotos", "taxClearances", "declarationOfAge", "naturalizationDoc"}) {
            perform(get("/inspection/9/documents/" + documentId), "INSP_R")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("The file for this document is missing"))
                    .andExpect(content().string(not(containsString("TOP-SECRET"))));
        }
        perform(get("/inspection/9/documents/oathDeclaration"), "INSP_R")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("This document was not uploaded"));

        perform(get("/inspection/9/documents/feeReceipt"), "INSP_R")
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(content().string("%PDF-1.4 receipt"));

        perform(get("/inspection/9/review"), "INSP_R").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.documents", hasSize(20)))
                .andExpect(jsonPath("$.data.documents[0].available").value(false))
                .andExpect(jsonPath("$.data.documents[1].available").value(false))
                .andExpect(jsonPath("$.data.documents[2].available").value(false))
                .andExpect(jsonPath("$.data.documents[4].id").value("feeReceipt"))
                .andExpect(jsonPath("$.data.documents[4].available").value(true))
                .andExpect(jsonPath("$.data.documents[4].fileName").value("receipt.pdf"))
                .andExpect(jsonPath("$.data.documents[4].size").value(16))
                // No server path, inside or outside the upload directory, is ever returned
                .andExpect(content().string(not(containsString(BASE.toString()))))
                .andExpect(content().string(not(containsString("secret.txt"))))
                .andExpect(content().string(not(containsString("githubusercontent"))));
    }

    // --- fixtures ---

    private void businessApplication() {
        BusinessRegistration business = new BusinessRegistration();
        business.setId(11L);
        business.setBusinessName("Green Valley Ltd");
        business.setBusinessNumber("BN-12345");
        business.setOwnerName("Chika Eze");
        business.setEmail("chika@example.com");
        business.setPhone("08031112222");
        business.setAddress("12 Library Avenue");
        business.setDateRegistered(LocalDate.of(2026, 12, 1));
        business.setBusinessType(BusinessType.builder().id(7L).name("Retail").build());
        business.setLocalGovernment(LocalGovernment.builder().id("lga-1").name("Umuahia North").build());
        business.setWard(Ward.builder().id("ward-1").name("Ibeku East I").build());
        business.setAuthorizationUrl("https://checkout.paystack.com/abc");
        business.setPermitUrl("/uploads/permit_1.pdf");
        Inspection inspection = inspection(7L, "TRK-1");
        inspection.setBusinessRegistration(business);
        when(inspections.findById(7L)).thenReturn(Optional.of(inspection));

        User applicant = new User();
        applicant.setFirstName("Chika");
        applicant.setLastName("Eze");
        applicant.setEmail("chika@example.com");
        applicant.setPhoneNumber("08031112222");
        applicant.setPassword("$2a$10$hash");
        when(trackings.findByTrackingReference("TRK-1")).thenReturn(Optional.of(ApplicationTracking.builder()
                .id(21L).trackingReference("TRK-1").serviceId("COMMERCE_BUSINESS").applicationId(11L).user(applicant).build()));
        when(histories.findByTrackingIdOrderByCreatedAtAsc(21L)).thenReturn(List.of(ApplicationTrackingHistory.builder()
                .status(ApplicationStatus.PENDING).stage("PAYMENT_CONFIRMED").changedBy("System")
                .comment("Payment confirmed").createdAt(LocalDateTime.of(2026, 12, 20, 10, 0)).build()));
    }

    private CustomaryAllocationApplication customaryApplication() {
        CustomaryAllocationApplication application = new CustomaryAllocationApplication();
        application.setId(3L);
        application.setFirstName("Ada");
        application.setLastName("Obi");
        application.setPassportPhoto("/api/land/customary/3/documents/passportPhoto");
        Inspection inspection = inspection(8L, null);
        inspection.setCustomaryAllocationApplication(application);
        when(inspections.findById(8L)).thenReturn(Optional.of(inspection));
        when(landDocuments.findInfo(LandDocumentOwner.CUSTOMARY, 3L))
                .thenReturn(List.of(new LandDocumentInfo("passportPhoto", "passport.png", "image/png", 4)));
        return application;
    }

    private static Inspection inspection(Long id, String trackingReference) {
        Inspection inspection = new Inspection();
        inspection.setId(id);
        inspection.setStatus(Status.PENDING);
        inspection.setPaymentStatus(PaymentStatus.PAID);
        inspection.setTrackingReference(trackingReference);
        return inspection;
    }

    private ResultActions perform(MockHttpServletRequestBuilder call, String... authorities) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p", authorities));
        return mvc.perform(call);
    }
}
