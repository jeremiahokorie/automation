package com.automation.core.settings;

import com.automation.core.global.exception.ApiException;
import com.automation.core.settings.dto.request.UpdateBrandingRequest;
import com.automation.core.settings.dto.response.BrandingResponse;
import com.automation.core.settings.enums.BrandingAssetKind;
import com.automation.core.settings.model.BrandingAsset;
import com.automation.core.settings.repository.BrandingAssetRepository;
import com.automation.core.settings.repository.SystemSettingRepository;
import com.automation.core.settings.service.BrandingService;
import com.automation.core.settings.service.SettingsEditor;
import jakarta.persistence.Column;
import jakarta.persistence.EntityManager;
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

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Random;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Branding saved in an in-memory database, so storing and reading images is tested for real. */
@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:branding;MODE=MySQL;NON_KEYWORDS=USER,VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class BrandingServiceTest {

    @Configuration
    @EntityScan("com.automation")
    @EnableJpaRepositories(basePackageClasses = SystemSettingRepository.class)
    static class Config {
    }

    static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16};
    static final byte[] ICO = {0, 0, 1, 0, 1, 0, 16, 16};

    @Autowired SystemSettingRepository settings;
    @Autowired BrandingAssetRepository assets;
    @Autowired EntityManager em;

    private BrandingService service;

    @BeforeEach
    void setUp() {
        SettingsEditor editor = mock(SettingsEditor.class);
        when(editor.email()).thenReturn("super@x.ng");
        when(editor.displayName()).thenReturn("Ada Obi");
        service = new BrandingService(settings, assets, editor);
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("global@x.ng", null, "ROLE_GLOBALADMIN", "ROLE_SUPERADMIN"));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    /**
     * H2 has no TINYBLOB limit, so this guards the mapping itself: without the column definition, Hibernate's MySQL
     * dialect creates a 255-byte TINYBLOB that refuses every real image.
     */
    @Test
    void imageColumnIsAMediumBlob() throws NoSuchFieldException {
        Column column = BrandingAsset.class.getDeclaredField("content").getAnnotation(Column.class);
        assertEquals(16777215, column.length()); // which MySQL makes a MEDIUMBLOB; see LandDocumentStorageTest
        assertFalse(column.nullable());
    }

    @Test
    void imageColumnHoldsARealImage() {
        byte[] image = new byte[300 * 1024];
        new Random(42).nextBytes(image);
        System.arraycopy(PNG, 0, image, 0, PNG.length);
        assets.saveAndFlush(new BrandingAsset(BrandingAssetKind.LOGO, "image/png", image, 1, LocalDateTime.now(), "Ada Obi"));
        em.clear();

        assertArrayEquals(image, assets.findById(BrandingAssetKind.LOGO).orElseThrow().getContent());
    }

    @Test
    void nothingSavedGivesNulls() {
        assertEquals(new BrandingResponse(null, null, null, null, null), service.get());
    }

    @Test
    void saveTrimsTheNameAndStoresABlankTaglineAsNull() {
        BrandingResponse saved = service.update(new UpdateBrandingRequest("  Abia Digital  ", "   "));

        assertEquals("Abia Digital", saved.appName());
        assertNull(saved.tagline());
        assertNotNull(saved.updatedAt());
        assertEquals(saved.appName(), service.get().appName());

        assertEquals("Citizen Services", service.update(new UpdateBrandingRequest("Abia Digital", " Citizen Services ")).tagline());
    }

    @Test
    void nameMustBe2To60Characters() {
        for (String name : new String[]{"A", " A ", "", null, "x".repeat(61)}) {
            ApiException e = assertThrows(ApiException.class, () -> service.update(new UpdateBrandingRequest(name, null)), String.valueOf(name));
            assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
            assertEquals("Enter the application name", e.getMessage());
        }
        ApiException e = assertThrows(ApiException.class, () -> service.update(new UpdateBrandingRequest("Abia", "x".repeat(81))));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("Abia", service.update(new UpdateBrandingRequest("Abia", "x".repeat(80))).appName());
    }

    @Test
    void pngLogoIsStoredAndEachUploadGetsANewVersion() {
        String first = service.upload(BrandingAssetKind.LOGO, file("logo.png", PNG)).logoUrl();
        assertTrue(first.startsWith("/api/settings/branding/logo?v="), first);

        String second = service.upload(BrandingAssetKind.LOGO, file("logo.png", PNG)).logoUrl();
        assertNotEquals(first, second);

        BrandingAsset image = service.image(BrandingAssetKind.LOGO).orElseThrow();
        assertArrayEquals(PNG, image.getContent());
        assertEquals("image/png", image.getContentType());
        assertNull(service.get().faviconUrl());
    }

    @Test
    void typeComesFromTheBytesNotTheName() {
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8);
        ApiException e = assertThrows(ApiException.class, () -> service.upload(BrandingAssetKind.LOGO, file("logo.png", svg)));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("Choose a PNG, JPG or WebP image.", e.getMessage());

        e = assertThrows(ApiException.class, () -> service.upload(BrandingAssetKind.FAVICON, file("favicon.ico", JPEG)));
        assertEquals("Choose a PNG or ICO image.", e.getMessage());
        e = assertThrows(ApiException.class, () -> service.upload(BrandingAssetKind.FAVICON, null));
        assertEquals("Choose a PNG or ICO image.", e.getMessage());

        // A JPEG named .png is still a JPEG
        service.upload(BrandingAssetKind.LOGO, file("logo.png", JPEG));
        assertEquals("image/jpeg", service.image(BrandingAssetKind.LOGO).orElseThrow().getContentType());

        byte[] webp = "RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.ISO_8859_1);
        service.upload(BrandingAssetKind.LOGO, file("logo", webp));
        assertEquals("image/webp", service.image(BrandingAssetKind.LOGO).orElseThrow().getContentType());

        service.upload(BrandingAssetKind.FAVICON, file("favicon.ico", ICO));
        assertEquals("image/x-icon", service.image(BrandingAssetKind.FAVICON).orElseThrow().getContentType());
        assertTrue(service.get().faviconUrl().startsWith("/api/settings/branding/favicon?v="));
    }

    @Test
    void imagesOverTheLimitAreRefused() {
        byte[] big = Arrays.copyOf(PNG, 1024 * 1024 + 1);
        ApiException e = assertThrows(ApiException.class, () -> service.upload(BrandingAssetKind.LOGO, file("logo.png", big)));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("The logo must be 1 MB or smaller.", e.getMessage());

        service.upload(BrandingAssetKind.LOGO, file("logo.png", Arrays.copyOf(PNG, 1024 * 1024)));

        e = assertThrows(ApiException.class, () -> service.upload(BrandingAssetKind.FAVICON, file("f.png", Arrays.copyOf(PNG, 256 * 1024 + 1))));
        assertEquals("The favicon must be 256 KB or smaller.", e.getMessage());
    }

    @Test
    void deleteRestoresTheDefault() {
        service.upload(BrandingAssetKind.LOGO, file("logo.png", PNG));

        BrandingResponse afterDelete = service.delete(BrandingAssetKind.LOGO);
        assertNull(afterDelete.logoUrl());
        assertTrue(service.image(BrandingAssetKind.LOGO).isEmpty());

        // Nothing to delete is not an error
        assertNull(service.delete(BrandingAssetKind.LOGO).logoUrl());
        assertNull(service.delete(BrandingAssetKind.FAVICON).faviconUrl());
    }

    @Test
    void onlyGlobalAdminsCanChangeBranding() {
        for (String[] authorities : new String[][]{{"ROLE_ADMIN", "SYS_CFG"}, {"ROLE_SUPERADMIN"}}) {
            SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("admin@x.ng", null, authorities));
            AccessDeniedException e = assertThrows(AccessDeniedException.class, () -> service.update(new UpdateBrandingRequest("Abia", null)));
            assertEquals("Only a global admin can manage system settings", e.getMessage());
            assertThrows(AccessDeniedException.class, () -> service.upload(BrandingAssetKind.LOGO, file("logo.png", PNG)));
            assertThrows(AccessDeniedException.class, () -> service.delete(BrandingAssetKind.LOGO));
        }
        // Reading stays open to everyone
        assertNull(service.get().appName());
    }

    private static MockMultipartFile file(String name, byte[] bytes) {
        return new MockMultipartFile("file", name, "image/png", bytes);
    }
}
