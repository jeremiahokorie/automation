package com.automation.postgres;

import com.automation.core.basepa.repository.EnvironmentRepository;
import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.commerce.repository.BusinessTypeRepository;
import com.automation.core.demandnotice.enums.DemandNoticeStatus;
import com.automation.core.demandnotice.repository.DemandNoticeRepository;
import com.automation.core.global.model.Role;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.PermissionRepository;
import com.automation.core.global.repository.RoleRepository;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.lands.enums.LandDocumentOwner;
import com.automation.core.lands.model.LandDocument;
import com.automation.core.lands.repository.LandDocumentRepository;
import com.automation.core.lga.repository.LocalGovernmentRepository;
import com.automation.core.lga.repository.WardRepository;
import com.automation.core.payment.repository.PaymentRepository;
import com.automation.core.permit.repository.PermitRecordRepository;
import com.automation.core.tracking.repository.ApplicationTrackingRepository;
import com.automation.core.wardactivity.repository.ActivityReportRepository;
import com.automation.util.enums.Status;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Starts the whole application with the postgres profile on a real, empty PostgreSQL. Hibernate only validates the
 * schema here, so this fails when an entity changes without a migration in db/postgres.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.mail.password=unused",
        "github.token=unused",
        "paystack.reconcile.enabled=false"
})
@ActiveProfiles("postgres")
@Transactional
class PostgresApplicationTest {

    private static EmbeddedPostgres postgres;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws IOException {
        postgres = EmbeddedPostgres.start();
        registry.add("POSTGRES_URL", () -> postgres.getJdbcUrl("postgres", "postgres"));
        registry.add("POSTGRES_USER", () -> "postgres");
        registry.add("POSTGRES_PASSWORD", () -> "unused");
    }

    @AfterAll
    static void stop() throws IOException {
        postgres.close();
    }

    private static final Pageable PAGE = PageRequest.of(0, 10);
    private static final LocalDateTime FROM = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final LocalDateTime TO = LocalDateTime.of(2027, 1, 1, 0, 0);

    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired PermissionRepository permissions;
    @Autowired LocalGovernmentRepository localGovernments;
    @Autowired WardRepository wards;
    @Autowired BusinessTypeRepository businessTypes;
    @Autowired BusinessRepository businesses;
    @Autowired EnvironmentRepository environment;
    @Autowired PaymentRepository payments;
    @Autowired ApplicationTrackingRepository tracking;
    @Autowired ActivityReportRepository activityReports;
    @Autowired DemandNoticeRepository demandNotices;
    @Autowired PermitRecordRepository permits;
    @Autowired InspectionRepository inspections;
    @Autowired LandDocumentRepository landDocuments;

    @Test
    void startsWithReferenceDataAndNoUsers() {
        assertEquals(17, localGovernments.count());
        assertEquals(184, wards.count());
        assertEquals(15, businessTypes.count());
        assertEquals(0, users.count());
        Role global = roles.findByValue("GLOBALADMIN").orElseThrow();
        assertEquals(permissions.count(), global.getPermissions().size());
        assertTrue(roles.findByValue("USER").orElseThrow().permissionValues().containsAll(List.of("TRN_R", "TRN_W")));
        assertTrue(roles.findByValue("STAFF").orElseThrow().permissionValues().containsAll(List.of("DN_R", "DN_W", "TRN_A")));
    }

    @Test
    void findsAUserByEmailInAnyCase() {
        User user = User.builder().firstName("Ada").lastName("Obi").email("Ada.Obi@Example.com")
                .roles(new ArrayList<>(List.of(roles.findByValue("USER").orElseThrow()))).build();
        users.saveAndFlush(user);

        assertEquals(user.getId(), users.findByEmail("ada.obi@example.COM").orElseThrow().getId());
        assertEquals(user.getId(), users.findByemail("ada.obi@example.com").getId());
        assertEquals(1, users.searchPayers("%ada obi%", "ada obi", PAGE).size());
        assertTrue(users.findWithoutRole().isEmpty());
        assertEquals(1, users.findByIdForUpdate(user.getId()).orElseThrow().getRoles().size());
    }

    @Test
    void storesFilesAsBytes() {
        byte[] content = {0, 1, 2, (byte) 0xFF};
        LandDocument document = new LandDocument();
        document.setOwnerType(LandDocumentOwner.CUSTOMARY);
        document.setApplicationId(7L);
        document.setFieldName("passportPhoto");
        document.setFileName("a.png");
        document.setContentType("image/png");
        document.setSize(content.length);
        document.setContent(content);
        document.setUploadedAt(FROM);
        document.setUploadedBy("ada@example.com");
        landDocuments.saveAndFlush(document);
        assertArrayEquals(content, landDocuments.findByOwnerTypeAndApplicationIdAndFieldName(
                LandDocumentOwner.CUSTOMARY, 7L, "passportPhoto").orElseThrow().getContent());
    }

    /** PostgreSQL rejects a parameter whose type it cannot work out, such as a null date in ":start IS NULL". */
    @Test
    void reportQueriesRunWithAndWithoutFilters() {
        for (LocalDateTime[] range : new LocalDateTime[][]{{null, null}, {FROM, TO}}) {
            Long owner = range[0] == null ? null : 1L;
            Status status = range[0] == null ? null : Status.PENDING;
            assertEquals(0, businesses.findReportRows(owner, status, range[0], range[1], PAGE).getTotalElements());
            assertEquals(0, environment.findReportRows(owner, status, range[0], range[1], PAGE).getTotalElements());
            assertEquals(0, payments.findReportRows(owner, null, null, range[0], range[1], PAGE).getTotalElements());
            assertEquals(0, payments.sumReceived(owner, null, null, range[0], range[1]).signum());
            assertEquals(0, tracking.findReportRows(owner, null, null, null, range[0], range[1], PAGE).getTotalElements());
            LocalDate from = range[0] == null ? null : range[0].toLocalDate();
            LocalDate to = range[1] == null ? null : range[1].toLocalDate();
            assertEquals(0, activityReports.searchAll(null, null, null, from, to, PAGE).getTotalElements());
            assertEquals(0, activityReports.searchByWard("w", null, null, from, to, PAGE).getTotalElements());
        }
    }

    @Test
    void searchesRunWithAndWithoutFilters() {
        List<DemandNoticeStatus> live = List.of(DemandNoticeStatus.SERVED);
        for (String pattern : new String[]{null, "%ada%"}) {
            assertEquals(0, demandNotices.search(null, null, null, null, true, live, LocalDate.now(), pattern, PAGE).getTotalElements());
            assertEquals(0, permits.search(List.of("SCHOOL_REG"), null, null, true, false, pattern, PAGE).getTotalElements());
        }
        assertTrue(permits.findIssued("X", List.of("SCHOOL_REG")).isEmpty());
        assertTrue(demandNotices.totalsByMda(live).isEmpty());
        assertTrue(demandNotices.findOverlaps(1L, List.of(0L), live, 1L, LocalDate.now(), LocalDate.now()).isEmpty());
        assertEquals(0, inspections.findPendingApproval(List.of(Status.PENDING), PAGE).getTotalElements());
    }
}
