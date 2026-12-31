package com.automation.core.lands;

import com.automation.core.lands.enums.LandDocumentOwner;
import com.automation.core.lands.model.LandDocument;
import com.automation.core.lands.repository.LandDocumentRepository;
import jakarta.persistence.EntityManager;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import java.time.LocalDateTime;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** The document table holds real files, and one row per document of an application. */
@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:landdocs;MODE=MySQL;NON_KEYWORDS=USER,VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class LandDocumentStorageTest {

    @Configuration
    @EntityScan("com.automation")
    @EnableJpaRepositories(basePackageClasses = LandDocumentRepository.class)
    static class Config {
    }

    @Autowired LandDocumentRepository repository;
    @Autowired EntityManager em;

    /** H2 has no TINYBLOB limit, so this guards the MySQL column type itself. */
    @Test
    void contentColumnIsAMediumBlobInMySql() {
        assertEquals("mediumblob", contentType("org.hibernate.dialect.MySQLDialect"));
    }

    @Test
    void contentColumnIsBytesInPostgres() {
        assertEquals("bytea", contentType("org.hibernate.dialect.PostgreSQLDialect"));
    }

    private static String contentType(String dialect) {
        try (StandardServiceRegistry registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", dialect)
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", false).build()) {
            Metadata metadata = new MetadataSources(registry).addAnnotatedClass(LandDocument.class).buildMetadata();
            return metadata.getEntityBinding(LandDocument.class.getName()).getProperty("content")
                    .getColumns().get(0).getSqlType(metadata);
        }
    }

    @Test
    void holdsAFullSizeDocument() {
        byte[] content = new byte[1024 * 1024];
        new Random(1).nextBytes(content);
        repository.saveAndFlush(document("passportPhoto", content));
        em.clear();

        LandDocument read = repository.findByOwnerTypeAndApplicationIdAndFieldName(LandDocumentOwner.CUSTOMARY, 7L, "passportPhoto").orElseThrow();
        assertArrayEquals(content, read.getContent());
    }

    @Test
    void oneRowPerDocumentOfAnApplication() {
        repository.saveAndFlush(document("passportPhoto", new byte[]{1}));
        assertThrows(DataIntegrityViolationException.class, () -> repository.saveAndFlush(document("passportPhoto", new byte[]{2})));
    }

    private static LandDocument document(String field, byte[] content) {
        LandDocument d = new LandDocument();
        d.setOwnerType(LandDocumentOwner.CUSTOMARY);
        d.setApplicationId(7L);
        d.setFieldName(field);
        d.setFileName(field + ".pdf");
        d.setContentType("application/pdf");
        d.setSize(content.length);
        d.setContent(content);
        d.setUploadedAt(LocalDateTime.now());
        return d;
    }
}
