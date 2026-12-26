package com.automation.core.settings;

import com.automation.config.SignatoryInitializer;
import com.automation.core.global.exception.ApiException;
import com.automation.core.settings.dto.request.UpdateSignatoryRequest;
import com.automation.core.settings.dto.response.SignatoryResponse;
import com.automation.core.settings.enums.SignatoryKey;
import com.automation.core.settings.repository.PermitSignatoryRepository;
import com.automation.core.settings.repository.PermitSignatureImageRepository;
import com.automation.core.settings.service.SettingsEditor;
import com.automation.core.settings.service.SignatoryService;
import com.automation.util.PermitSignature;
import jakarta.persistence.EntityManager;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Signatories saved in an in-memory database, so the start-up defaults and the stored image are tested for real. */
@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:signatories;MODE=MySQL;NON_KEYWORDS=USER,VALUE,KEY",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class SignatoryServiceTest {

    @Configuration
    @EntityScan("com.automation")
    @EnableJpaRepositories(basePackageClasses = PermitSignatoryRepository.class)
    static class Config {
    }

    @Autowired PermitSignatoryRepository signatories;
    @Autowired PermitSignatureImageRepository images;
    @Autowired EntityManager em;

    private SignatoryService service;

    @BeforeEach
    void setUp() {
        SettingsEditor editor = mock(SettingsEditor.class);
        when(editor.email()).thenReturn("global@x.ng");
        service = new SignatoryService(signatories, images, editor);
        new SignatoryInitializer(signatories).run(null);
        flush();
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("global@x.ng", null, "ROLE_GLOBALADMIN", "ROLE_SUPERADMIN"));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void theSixSignatoriesExistAfterStartUpWithTheDefaultTitles() {
        List<SignatoryResponse> list = service.list();

        assertEquals(List.of(SignatoryKey.COMMERCE, SignatoryKey.ENVIRONMENT, SignatoryKey.EDUCATION, SignatoryKey.HEALTH,
                SignatoryKey.LANDS, SignatoryKey.TRANSPORTATION), list.stream().map(SignatoryResponse::key).toList());
        assertEquals(6, signatories.count());
        SignatoryResponse health = list.get(3);
        assertEquals("Ministry of Health", health.ministry());
        assertEquals("Honourable Commissioner for Health", health.title());
        assertEquals(List.of("Health Facility Licence", "Research Ethical Approval"), health.documents());
        assertNull(health.name());
        assertNull(health.signatureUrl());
        assertNull(health.updatedAt());
        assertNull(health.updatedBy());
        assertEquals("Honourable Commissioner for Transportation", list.get(5).title());
        assertEquals(List.of("Commercial Vehicle Licence"), list.get(5).documents());
    }

    @Test
    void startUpNeverChangesASavedSignatory() {
        service.update("HEALTH", new UpdateSignatoryRequest("Commissioner for Health", "Dr. Ngozi Okafor"));
        flush();

        new SignatoryInitializer(signatories).run(null);
        flush();

        assertEquals("Commissioner for Health", signatories.findById(SignatoryKey.HEALTH).orElseThrow().getTitle());
        assertEquals(6, signatories.count());
    }

    @Test
    void updateTrimsAndTheListShowsTheChange() {
        SignatoryResponse updated = service.update("health", new UpdateSignatoryRequest("  Hon. Commissioner for Health  ", "  Dr. Ngozi Okafor "));
        flush();

        assertEquals("Hon. Commissioner for Health", updated.title());
        assertEquals("Dr. Ngozi Okafor", updated.name());
        assertEquals("global@x.ng", updated.updatedBy());
        assertNotNull(updated.updatedAt());
        SignatoryResponse listed = service.list().get(3);
        assertEquals("Hon. Commissioner for Health", listed.title());
        assertEquals("Dr. Ngozi Okafor", listed.name());

        // A blank name removes it
        assertNull(service.update("HEALTH", new UpdateSignatoryRequest("Hon. Commissioner for Health", "   ")).name());
    }

    @Test
    void updateValidatesTheTitleAndName() {
        assertBadRequest("Enter the title printed under the signature", () -> service.update("HEALTH", new UpdateSignatoryRequest("  ", "A")));
        assertBadRequest("Enter the title printed under the signature", () -> service.update("HEALTH", new UpdateSignatoryRequest(null, null)));
        assertBadRequest("Enter the title printed under the signature", () -> service.update("HEALTH", null));
        assertBadRequest("The title must be 120 characters or fewer", () -> service.update("HEALTH", new UpdateSignatoryRequest("t".repeat(121), null)));
        assertBadRequest("The name must be 120 characters or fewer", () -> service.update("HEALTH", new UpdateSignatoryRequest("Title", "n".repeat(121))));
        // 120 is allowed, after trimming
        assertEquals(120, service.update("HEALTH", new UpdateSignatoryRequest(" " + "t".repeat(120) + " ", null)).title().length());
    }

    @Test
    void anUnknownKeyIs404() {
        for (Runnable call : List.<Runnable>of(
                () -> service.update("POLICE", new UpdateSignatoryRequest("Title", null)),
                () -> service.upload("POLICE", file(png(300, 80))),
                () -> service.deleteSignature("POLICE"),
                () -> service.image("POLICE"),
                () -> service.sample("POLICE"))) {
            ApiException e = assertThrows(ApiException.class, call::run);
            assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
            assertEquals("Signatory not found", e.getMessage());
        }
    }

    @Test
    void aPngAndAJpegAreAcceptedAndEachUploadChangesTheUrl() throws Exception {
        byte[] png = png(300, 80);
        String first = service.upload("HEALTH", file(png)).signatureUrl();
        flush();
        assertTrue(first.startsWith("/api/settings/signatories/HEALTH/signature?v="), first);
        SignatoryService.SignatureImage stored = service.image("HEALTH");
        assertEquals("image/png", stored.contentType());
        assertArrayEquals(png, stored.content());

        byte[] jpeg = jpeg(300, 80);
        String second = service.upload("HEALTH", file(jpeg)).signatureUrl();
        flush();
        assertNotEquals(first, second);
        assertEquals("image/jpeg", service.image("HEALTH").contentType());
        assertArrayEquals(jpeg, service.image("HEALTH").content());
        assertEquals(1, images.count());
    }

    @Test
    void uploadRefusesAnythingButAReadablePngOrJpegOf512KbOrLess() throws Exception {
        String wrongType = "Choose a PNG or JPG image of the signature.";
        assertBadRequest(wrongType, () -> service.upload("HEALTH", file(image("gif", 300, 80))));
        byte[] pdf = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n".getBytes();
        assertBadRequest(wrongType, () -> service.upload("HEALTH", new MockMultipartFile("file", "signature.png", "image/png", pdf)));
        assertBadRequest(wrongType, () -> service.upload("HEALTH", null));

        byte[] large = Arrays.copyOf(png(300, 80), 512 * 1024 + 1);
        assertBadRequest("The signature must be 512 KB or smaller.", () -> service.upload("HEALTH", file(large)));

        byte[] valid = png(300, 80);
        byte[] corrupt = Arrays.copyOf(valid, valid.length / 2);
        assertBadRequest("The signature image could not be read.", () -> service.upload("HEALTH", file(corrupt)));

        assertNull(service.list().get(3).signatureUrl());
        assertEquals(0, images.count());
    }

    @Test
    void deleteClearsTheSignatureAndTheImageIsThen404() throws Exception {
        service.upload("HEALTH", file(png(300, 80)));
        flush();

        SignatoryResponse deleted = service.deleteSignature("HEALTH");
        flush();

        assertNull(deleted.signatureUrl());
        assertNull(service.list().get(3).signatureUrl());
        ApiException e = assertThrows(ApiException.class, () -> service.image("HEALTH"));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
        assertEquals("No signature has been uploaded", e.getMessage());
        // Deleting again changes nothing
        assertNull(service.deleteSignature("HEALTH").signatureUrl());
    }

    @Test
    void permitGenerationReadsTheCurrentSignatory() throws Exception {
        byte[] png = png(300, 80);
        service.update("LANDS", new UpdateSignatoryRequest("Commissioner for Lands", "Chief Obi"));
        service.upload("LANDS", file(png));
        flush();

        PermitSignature signature = service.signatureForMinistry("ABIA STATE MINISTRY OF LANDS");
        assertEquals("Commissioner for Lands", signature.title());
        assertEquals("Chief Obi", signature.name());
        assertArrayEquals(png, signature.image());
        assertNull(service.signatureFor(SignatoryKey.COMMERCE).image());
        assertNull(service.signatureForMinistry("ABIA STATE MINISTRY OF WORKS"));
    }

    @Test
    void theSampleIsAPdfStampedSampleWithTheSignatory() throws Exception {
        service.update("TRANSPORTATION", new UpdateSignatoryRequest("Commissioner for Transportation", "Engr. Uche Kalu"));
        service.upload("TRANSPORTATION", file(png(300, 80)));
        flush();

        for (SignatoryKey key : SignatoryKey.values()) {
            byte[] pdf = service.sample(key.name());
            assertEquals("%PDF", new String(pdf, 0, 4), key.name());
            String text = text(pdf);
            assertTrue(text.contains("SAMPLE"), key + ": " + text);
        }
        String transport = text(service.sample("TRANSPORTATION"));
        assertTrue(transport.contains("Engr. Uche Kalu"), transport);
        assertTrue(transport.contains("Commissioner for Transportation"), transport);
        assertTrue(transport.contains("COMMERCIAL VEHICLE LICENCE"), transport);
    }

    @Test
    void everyMethodIsRefusedToASuperAdminWhoIsNotAGlobalAdmin() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("super@x.ng", null, "ROLE_SUPERADMIN"));
        for (Runnable call : List.<Runnable>of(
                () -> service.list(),
                () -> service.update("HEALTH", new UpdateSignatoryRequest("Title", null)),
                () -> service.upload("HEALTH", file(png(300, 80))),
                () -> service.deleteSignature("HEALTH"),
                () -> service.image("HEALTH"),
                () -> service.sample("HEALTH"))) {
            assertThrows(AccessDeniedException.class, call::run);
        }
    }

    // ---------------------------------------------------------------- helpers

    private void flush() {
        em.flush();
        em.clear();
    }

    private static void assertBadRequest(String message, Runnable call) {
        ApiException e = assertThrows(ApiException.class, call::run);
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals(message, e.getMessage());
    }

    private static MockMultipartFile file(byte[] bytes) {
        return new MockMultipartFile("file", "signature.png", "image/png", bytes);
    }

    static byte[] png(int width, int height) {
        return image("png", width, height);
    }

    static byte[] jpeg(int width, int height) {
        return image("jpg", width, height);
    }

    static byte[] image(String format, int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, width, height);
        g.setColor(Color.BLUE);
        g.drawLine(10, height - 10, width - 10, 10);
        g.dispose();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            assertTrue(ImageIO.write(image, format, out), format);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String text(byte[] pdf) throws IOException {
        try (PDDocument document = PDDocument.load(pdf)) {
            return new PDFTextStripper().getText(document).replaceAll("\\s+", " ");
        }
    }
}
