package com.automation.core.lands;

import com.automation.core.global.exception.ApiException;
import com.automation.core.global.exception.ResourceNotFoundException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.lands.dto.request.CustomaryAllocationRequest;
import com.automation.core.lands.dto.response.LandSubmissionResponse;
import com.automation.core.lands.enums.LandDocumentOwner;
import com.automation.core.lands.model.CustomaryAllocationApplication;
import com.automation.core.lands.model.LandDocument;
import com.automation.core.lands.repository.*;
import com.automation.core.lands.service.service.StorageService;
import com.automation.core.lands.service.serviceImpl.LandApplicationServiceImpl;
import com.automation.core.lands.service.serviceImpl.LandDocumentService;
import com.automation.core.payment.dto.response.ApplicationPaymentInfo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Customary land documents: checked, stored in the database, and opened by the applicant or staff only. */
class CustomaryLandUploadTest {

    static final byte[] PDF = "%PDF-1.7\n1 0 obj".getBytes(StandardCharsets.US_ASCII);
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16};
    static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0};

    private CustomaryAllocationRepository applications;
    private LandDocumentRepository documents;
    private StorageService githubStorage;
    private LandApplicationServiceImpl service;
    private User applicant;
    private final Map<String, LandDocument> stored = new HashMap<>();

    @BeforeEach
    void setUp() {
        applications = mock(CustomaryAllocationRepository.class);
        documents = mock(LandDocumentRepository.class);
        githubStorage = mock(StorageService.class);
        UserRepository users = mock(UserRepository.class);
        ApplicationWorkflowService workflow = mock(ApplicationWorkflowService.class);
        service = new LandApplicationServiceImpl(mock(LandApplicationRepository.class), mock(StatutoryApplicationRepository.class),
                githubStorage, applications, users, workflow, mock(StatutoryAllocationRepository.class), new LandDocumentService(documents));

        applicant = new User();
        applicant.setId(1L);
        applicant.setEmail("c1@x.ng");
        when(users.findByEmail("c1@x.ng")).thenReturn(Optional.of(applicant));
        when(workflow.open(any(), any(), any(), any(), any(), any())).thenReturn(mock(ApplicationPaymentInfo.class));
        when(applications.save(any())).thenAnswer(i -> {
            CustomaryAllocationApplication a = i.getArgument(0);
            if (a.getId() == null) a.setId(7L);
            return a;
        });
        // An in-memory stand-in for the document table
        when(documents.save(any())).thenAnswer(i -> {
            LandDocument d = i.getArgument(0);
            stored.put(d.getApplicationId() + "/" + d.getFieldName(), d);
            return d;
        });
        when(documents.findByOwnerTypeAndApplicationIdAndFieldName(eq(LandDocumentOwner.CUSTOMARY), any(), any()))
                .thenAnswer(i -> Optional.ofNullable(stored.get(i.getArgument(1) + "/" + i.getArgument(2))));
        signIn("c1@x.ng");
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void submittedDocumentsAreStoredAndLinked() throws Exception {
        Map<String, MultipartFile> files = new LinkedHashMap<>();
        files.put("data", new MockMultipartFile("data", "blob", "application/json", "{}".getBytes())); // the form, sent as a Blob
        files.put("passportPhoto", file("passportPhoto", "me.jpg", JPEG));
        files.put("tax_clearances", file("tax_clearances", "C:\\scans\\tax.pdf", PDF)); // older portal name
        files.put("affidavit", file("affidavit", "empty.pdf", new byte[0])); // left empty: skipped

        LandSubmissionResponse response = service.submitCustomaryApplication(request(), files);

        assertEquals(7L, response.formId());
        assertEquals(Map.of("passportPhoto", "Uploaded Successfully", "tax_clearances", "Uploaded Successfully"), response.uploads());
        assertArrayEquals(JPEG, stored.get("7/passportPhoto").getContent());
        assertEquals("image/jpeg", stored.get("7/passportPhoto").getContentType());
        assertEquals("application/pdf", stored.get("7/taxClearance").getContentType());
        assertEquals("tax.pdf", stored.get("7/taxClearance").getFileName());
        assertEquals(2, stored.size());

        CustomaryAllocationApplication saved = lastSaved();
        assertEquals("/api/land/customary/7/documents/passportPhoto", saved.getPassportPhoto());
        assertEquals("/api/land/customary/7/documents/taxClearance", saved.getTaxClearance());
        assertNull(saved.getAffidavit());
        verifyNoInteractions(githubStorage);
    }

    @Test
    void badFilesAreRefusedBeforeAnythingIsSaved() {
        assertRefused("Passport photograph must be a PDF, JPG or PNG file.",
                Map.of("passportPhoto", file("passportPhoto", "me.jpg", "<svg><script>alert(1)</script></svg>".getBytes())));
        assertRefused("Tax clearance must be 1 MB or smaller.",
                Map.of("taxClearance", file("taxClearance", "tax.pdf", Arrays.copyOf(PDF, 1024 * 1024 + 1))));
        ApiException e = assertThrows(ApiException.class, () -> service.submitCustomaryApplication(request(),
                Map.of("files", file("files", "me.jpg", JPEG))));
        assertTrue(e.getMessage().startsWith("'files' is not a customary land document. Send passportPhoto, taxClearance"), e.getMessage());

        Map<String, MultipartFile> twice = new LinkedHashMap<>();
        twice.put("passportPhoto", file("passportPhoto", "a.jpg", JPEG));
        twice.put("passport_photos", file("passport_photos", "b.jpg", JPEG));
        assertRefused("Passport photograph was sent twice.", twice);

        verify(applications, never()).save(any());
        verify(documents, never()).save(any());
    }

    @Test
    void aFileOfExactly1MbIsAccepted() throws Exception {
        service.submitCustomaryApplication(request(), Map.of("developmentSketch",
                file("developmentSketch", "sketch.png", Arrays.copyOf(PNG, 1024 * 1024))));
        assertEquals(1024 * 1024, stored.get("7/developmentSketch").getSize());
    }

    @Test
    void secondStepUploadsAndReplacesDocuments() throws Exception {
        CustomaryAllocationApplication application = existing(applicant);

        service.uploadFilesCustomary(7L, file("passportPhoto", "old.jpg", JPEG), null, null, file("communityConsentLetter", "c.pdf", PDF), null);
        service.uploadFilesCustomary(7L, file("passportPhoto", "new.png", PNG), null, null, null, null);

        assertEquals("new.png", stored.get("7/passportPhoto").getFileName());
        assertEquals("image/png", stored.get("7/passportPhoto").getContentType());
        assertEquals(2, stored.size());
        assertEquals("/api/land/customary/7/documents/communityConsentLetter", application.getCommunityConsentLetter());
        verifyNoInteractions(githubStorage);
    }

    @Test
    void secondStepIsOnlyForTheApplicantOrStaff() throws Exception {
        existing(applicant);
        signIn("someone@x.ng");
        assertThrows(AccessDeniedException.class,
                () -> service.uploadFilesCustomary(7L, file("passportPhoto", "me.jpg", JPEG), null, null, null, null));

        signIn("officer@x.ng", "INSP_R");
        service.uploadFilesCustomary(7L, file("passportPhoto", "me.jpg", JPEG), null, null, null, null);
        assertTrue(stored.containsKey("7/passportPhoto"));

        assertThrows(ResourceNotFoundException.class,
                () -> service.uploadFilesCustomary(99L, file("passportPhoto", "me.jpg", JPEG), null, null, null, null));
    }

    @Test
    void documentsOpenForTheApplicantAndStaffOnly() throws Exception {
        existing(applicant);
        service.uploadFilesCustomary(7L, null, file("taxClearance", "tax.pdf", PDF), null, null, null);

        assertArrayEquals(PDF, service.getCustomaryDocument(7L, "taxClearance").getContent());
        assertArrayEquals(PDF, service.getCustomaryDocument(7L, "tax_clearances").getContent());

        signIn("officer@x.ng", "INSP_R");
        assertArrayEquals(PDF, service.getCustomaryDocument(7L, "taxClearance").getContent());

        signIn("someone@x.ng");
        assertThrows(AccessDeniedException.class, () -> service.getCustomaryDocument(7L, "taxClearance"));

        signIn("c1@x.ng");
        assertThrows(ResourceNotFoundException.class, () -> service.getCustomaryDocument(7L, "affidavit"));
        assertThrows(ResourceNotFoundException.class, () -> service.getCustomaryDocument(7L, "password"));
        assertThrows(ResourceNotFoundException.class, () -> service.getCustomaryDocument(99L, "taxClearance"));
    }

    private void assertRefused(String message, Map<String, MultipartFile> files) {
        ApiException e = assertThrows(ApiException.class, () -> service.submitCustomaryApplication(request(), files));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals(message, e.getMessage());
    }

    private CustomaryAllocationApplication existing(User owner) {
        CustomaryAllocationApplication application = new CustomaryAllocationApplication();
        application.setId(7L);
        application.setCreatedBy(owner);
        when(applications.findById(7L)).thenReturn(Optional.of(application));
        return application;
    }

    private CustomaryAllocationApplication lastSaved() {
        var captor = org.mockito.ArgumentCaptor.forClass(CustomaryAllocationApplication.class);
        verify(applications, atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }

    private static CustomaryAllocationRequest request() {
        CustomaryAllocationRequest request = new CustomaryAllocationRequest();
        request.setFirstName("Ada");
        request.setLastName("Obi");
        request.setDescription("Customary allocation of farmland in my community");
        request.setDeclarationAccepted(true);
        return request;
    }

    private static MockMultipartFile file(String name, String fileName, byte[] bytes) {
        return new MockMultipartFile(name, fileName, "application/octet-stream", bytes);
    }

    private static void signIn(String email, String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(email, null, authorities));
    }
}
