package com.automation.core.lands;

import com.automation.core.declaration.model.ApplicationDeclaration;
import com.automation.core.global.exception.GlobalExceptionHandler;
import com.automation.core.inspection.service.review.StoredFileReader;
import com.automation.core.lands.controller.LandUploadReviewController;
import com.automation.core.lands.model.CertificateOfOccupancy;
import com.automation.core.lands.model.GroundRent;
import com.automation.core.lands.model.StatutoryAllocation;
import com.automation.core.lands.repository.CertificateOfOccupancyRepository;
import com.automation.core.lands.repository.GroundRentRepository;
import com.automation.core.lands.repository.StatutoryAllocationRepository;
import com.automation.core.lands.service.review.LandUploadReviewService;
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
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** The review of the Certificate of Occupancy, ground rent and statutory uploads, behind method security. */
@SpringJUnitConfig(LandUploadReviewEndpointTest.Config.class)
class LandUploadReviewEndpointTest {

    static final Path BASE;
    static final Path UPLOADS;
    static final Path SECRET;

    static {
        try {
            BASE = Files.createTempDirectory("land-review-test");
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
    @Import({LandUploadReviewController.class, LandUploadReviewService.class, StoredFileReader.class})
    static class Config {
    }

    @MockitoBean CertificateOfOccupancyRepository certificates;
    @MockitoBean GroundRentRepository groundRents;
    @MockitoBean StatutoryAllocationRepository statutory;

    @Autowired ApplicationContext context;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(context.getBean(LandUploadReviewController.class))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    // --- who may open it ---

    @Test
    void aCitizenWithTheReadPermissionsIsRefusedEveryEndpoint() throws Exception {
        for (MockHttpServletRequestBuilder call : allCalls()) {
            perform(call, "ROLE_USER", "COO_R", "GR_R", "STAT_ALLOC_R").andExpect(status().isForbidden());
        }
        verifyNoInteractions(certificates, groundRents, statutory);
    }

    @Test
    void anOfficerWithoutTheTypesReadPermissionIsRefused() throws Exception {
        for (MockHttpServletRequestBuilder call : allCalls()) {
            perform(call, "ROLE_STAFF", "INSP_R").andExpect(status().isForbidden());
        }
        verifyNoInteractions(certificates, groundRents, statutory);
    }

    @Test
    void aSuperAdminMayReviewAll() throws Exception {
        certificate();
        when(groundRents.findById(2L)).thenReturn(Optional.of(GroundRent.builder().id(2L).status(Status.PENDING).build()));
        when(statutory.findById(3L)).thenReturn(Optional.of(StatutoryAllocation.builder().id(3L).status(Status.PENDING).build()));
        for (String path : List.of("certificate-of-occupancy/1", "ground-rent/2", "statutory-allocation/3")) {
            perform(get("/api/lands/" + path + "/review"), "ROLE_SUPERADMIN").andExpect(status().isOk());
        }
    }

    @Test
    void anUnknownUploadIsNotFound() throws Exception {
        when(certificates.findById(99L)).thenReturn(Optional.empty());
        when(groundRents.findById(99L)).thenReturn(Optional.empty());
        when(statutory.findById(99L)).thenReturn(Optional.empty());
        for (String path : List.of("certificate-of-occupancy", "ground-rent", "statutory-allocation")) {
            for (String suffix : List.of("/review", "/documents/surveyData")) {
                perform(get("/api/lands/" + path + "/99" + suffix), "INSP_R", "COO_R", "GR_R", "STAT_ALLOC_R")
                        .andExpect(status().isNotFound())
                        .andExpect(jsonPath("$.message").value("Application not found"));
            }
        }
    }

    // --- content ---

    @Test
    void aCertificateOfOccupancyShowsItsFieldsDeclarationAndDocuments() throws Exception {
        certificate();

        perform(get("/api/lands/certificate-of-occupancy/1/review"), "INSP_R", "COO_R")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.type").value("CERTIFICATE_OF_OCCUPANCY"))
                .andExpect(jsonPath("$.data.serviceLabel").value("Certificate of Occupancy"))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.description").value("Title for my plot at Ohafia layout"))
                .andExpect(jsonPath("$.data.declarationVersion").value("1"))
                .andExpect(jsonPath("$.data.declarationAcceptedAt").exists())
                .andExpect(jsonPath("$.data.applicant.name").value("Ngozi Kalu"))
                .andExpect(jsonPath("$.data.applicant.email").value("ngozi@example.com"))
                .andExpect(jsonPath("$.data.applicant.phone").value(nullValue()))
                .andExpect(jsonPath("$.data.sections[0].title").value("Applicant"))
                .andExpect(jsonPath("$.data.sections[1].fields[0].label").value("Certificate issued"))
                .andExpect(jsonPath("$.data.sections[1].fields[0].value").value("No"))
                .andExpect(jsonPath("$.data.documents", hasSize(6)))
                .andExpect(jsonPath("$.data.documents[0].id").value("districtHeadLetter"))
                .andExpect(jsonPath("$.data.documents[0].available").value(true))
                .andExpect(jsonPath("$.data.documents[0].fileName").value("letter.pdf"))
                .andExpect(jsonPath("$.data.documents[0].contentType").value("application/pdf"))
                .andExpect(jsonPath("$.data.documents[1].id").value("salesAgreement"))
                .andExpect(jsonPath("$.data.documents[1].available").value(false))
                .andExpect(content().string(not(containsString(BASE.toString()))));
    }

    @Test
    void openingADocumentReturnsItsBytesInline() throws Exception {
        certificate();

        perform(get("/api/lands/certificate-of-occupancy/1/documents/districtHeadLetter"), "INSP_R", "COO_R")
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(content().string("%PDF-1.4 letter"))
                .andExpect(header().string("Content-Disposition", containsString("inline")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "private, no-store"));
    }

    @Test
    void aDocumentThatWasNotUploadedIsNotFound() throws Exception {
        certificate();
        for (String documentId : new String[]{"salesAgreement", "notADocument"}) {
            perform(get("/api/lands/certificate-of-occupancy/1/documents/" + documentId), "INSP_R", "COO_R")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("This document was not uploaded"));
        }
    }

    @Test
    void aGroundRentShowsTheLandAndItsOptionalFile() throws Exception {
        Path file = Files.write(UPLOADS.resolve("rent.png"), new byte[]{(byte) 0x89, 'P', 'N', 'G'});
        when(groundRents.findById(2L)).thenReturn(Optional.of(GroundRent.builder()
                .id(2L).baNo("BA/22").landNo("L-9").record("Folio 3").rent(15000.0).status(Status.REJECTED)
                .comment("Wrong folio").rejectionDate(LocalDate.of(2026, 12, 20)).optionalFile(file.toString()).build()));

        perform(get("/api/lands/ground-rent/2/review"), "INSP_R", "GR_R")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("GROUND_RENT"))
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.comment").value("Wrong folio"))
                .andExpect(jsonPath("$.data.rejectionDate").exists())
                .andExpect(jsonPath("$.data.description").value(nullValue()))
                .andExpect(jsonPath("$.data.applicant.name").value(nullValue()))
                .andExpect(jsonPath("$.data.sections[0].title").value("Land"))
                .andExpect(jsonPath("$.data.sections[0].fields[3].label").value("Rent"))
                .andExpect(jsonPath("$.data.sections[0].fields[3].value").value("15000"))
                .andExpect(jsonPath("$.data.documents", hasSize(1)))
                .andExpect(jsonPath("$.data.documents[0].id").value("file"))
                .andExpect(jsonPath("$.data.documents[0].available").value(true));

        perform(get("/api/lands/ground-rent/2/documents/file"), "INSP_R", "GR_R")
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"));
    }

    @Test
    void aStatutoryPathOutsideTheUploadDirectoryIsRefusedAndNeverRead() throws Exception {
        when(statutory.findById(3L)).thenReturn(Optional.of(StatutoryAllocation.builder()
                .id(3L).applicantName("Bola Ade").applicantEmail("bola@example.com").status(Status.PENDING)
                .passportPhotos(SECRET.toString())
                .taxClearances(UPLOADS.resolve("../secret.txt").toString())
                .declarationOfAge("https://raw.githubusercontent.com/x/y/z.pdf")
                .build()));

        for (String documentId : new String[]{"passportPhotos", "taxClearances", "declarationOfAge"}) {
            perform(get("/api/lands/statutory-allocation/3/documents/" + documentId), "INSP_R", "STAT_ALLOC_R")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("The file for this document is missing"))
                    .andExpect(content().string(not(containsString("TOP-SECRET"))));
        }

        perform(get("/api/lands/statutory-allocation/3/review"), "INSP_R", "STAT_ALLOC_R")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("STATUTORY_ALLOCATION"))
                .andExpect(jsonPath("$.data.applicant.name").value("Bola Ade"))
                .andExpect(jsonPath("$.data.documents", hasSize(5)))
                .andExpect(jsonPath("$.data.documents[*].available", everyItem(is(false))))
                .andExpect(content().string(not(containsString(BASE.toString()))))
                .andExpect(content().string(not(containsString("secret.txt"))))
                .andExpect(content().string(not(containsString("githubusercontent"))));
    }

    // --- fixtures ---

    private void certificate() throws IOException {
        Path letter = Files.write(UPLOADS.resolve("letter.pdf"), "%PDF-1.4 letter".getBytes(StandardCharsets.US_ASCII));
        when(certificates.findById(1L)).thenReturn(Optional.of(CertificateOfOccupancy.builder()
                .id(1L).applicantName("Ngozi Kalu").applicantEmail("ngozi@example.com").status(Status.PENDING)
                .createdAt(LocalDateTime.of(2026, 12, 18, 9, 0))
                .districtHeadLetter(letter.toString())
                .declaration(new ApplicationDeclaration("Title for my plot at Ohafia layout",
                        LocalDateTime.of(2026, 12, 18, 9, 0), "1"))
                .build()));
    }

    private static List<MockHttpServletRequestBuilder> allCalls() {
        return List.of(
                get("/api/lands/certificate-of-occupancy/1/review"),
                get("/api/lands/certificate-of-occupancy/1/documents/surveyData"),
                get("/api/lands/ground-rent/1/review"),
                get("/api/lands/ground-rent/1/documents/file"),
                get("/api/lands/statutory-allocation/1/review"),
                get("/api/lands/statutory-allocation/1/documents/passportPhotos"));
    }

    private ResultActions perform(MockHttpServletRequestBuilder call, String... authorities) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p", authorities));
        return mvc.perform(call);
    }
}
