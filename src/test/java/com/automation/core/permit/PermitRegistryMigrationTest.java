package com.automation.core.permit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Runs V5__permit_registry.sql in H2 (MySQL mode) and checks the backfill. H2 has no PREPARE, so the
 * add-column-if-missing statements are skipped and the columns are added first, as Hibernate would. The whole
 * script, including those statements, was checked through Flyway on MySQL.
 */
class PermitRegistryMigrationTest {

    private JdbcTemplate db;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        db = new JdbcTemplate(dataSource);
        db.execute("""
                CREATE TABLE application_tracking (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY, tracking_reference VARCHAR(255) NOT NULL,
                    current_status VARCHAR(255) NOT NULL, created_at DATETIME(6), updated_at DATETIME(6))""");
        db.execute("""
                CREATE TABLE application_tracking_history (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY, tracking_id BIGINT NOT NULL, status VARCHAR(255) NOT NULL,
                    stage VARCHAR(255), changed_by VARCHAR(255), created_at DATETIME(6))""");

        tracking(1, "TRK-APPROVED", "APPROVED", "2026-05-01T12:00");
        history(1, "IN_REVIEW", "officer@x.ng", "2026-03-01T09:00");
        history(1, "APPROVED", "First Admin", "2026-03-02T10:00");
        history(1, "APPROVED", "Super Admin", "2026-03-05T11:30"); // re-approved: the latest counts
        tracking(2, "TRK-NO-HISTORY", "APPROVED", "2026-04-01T08:00");
        tracking(3, "TRK-PENDING", "IN_REVIEW", "2026-04-02T08:00");

        for (String column : new String[]{"permit_status VARCHAR(20)", "permit_status_reason VARCHAR(500)",
                "permit_status_changed_by VARCHAR(255)", "permit_status_changed_at DATETIME(6)"}) {
            db.execute("ALTER TABLE application_tracking ADD COLUMN " + column);
        }
        runMigration();
    }

    private void runMigration() {
        String script;
        try {
            script = new ClassPathResource("db/migration/V5__permit_registry.sql").getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        // Drop comment lines, then split on ';' (the script has none inside strings)
        String withoutComments = script.lines().filter(line -> !line.trim().startsWith("--"))
                .collect(java.util.stream.Collectors.joining("\n"));
        java.util.Arrays.stream(withoutComments.split(";")).map(String::trim).filter(sql -> !sql.isEmpty())
                .filter(sql -> !sql.matches("(?is)^(SET|PREPARE|EXECUTE|DEALLOCATE)\\b.*"))
                .forEach(db::execute);
    }

    @Test
    void approvedApplicationsBecomeActivePermits() {
        assertEquals("ACTIVE", status("TRK-APPROVED"));
        assertEquals("ACTIVE", status("TRK-NO-HISTORY"));
        assertNull(status("TRK-PENDING"));
    }

    @Test
    void eachExistingPermitGetsOneIssuedEntryDatedFromItsApproval() {
        List<Map<String, Object>> rows = db.queryForList(
                "SELECT tracking_id, action, performed_by, performed_at FROM permit_history ORDER BY tracking_id");

        assertEquals(2, rows.size());
        assertEquals(1L, ((Number) rows.get(0).get("tracking_id")).longValue());
        assertEquals("ISSUED", rows.get(0).get("action"));
        assertEquals("Super Admin", rows.get(0).get("performed_by"));
        assertEquals(LocalDateTime.parse("2026-03-05T11:30"), ((Timestamp) rows.get(0).get("performed_at")).toLocalDateTime());

        // No APPROVED history entry: dated from the tracking record and attributed to the system
        assertEquals("System", rows.get(1).get("performed_by"));
        assertEquals(LocalDateTime.parse("2026-04-01T08:00"), ((Timestamp) rows.get(1).get("performed_at")).toLocalDateTime());
    }

    @Test
    void runningItAgainChangesNothing() {
        runMigration();
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM permit_history", Integer.class));
        assertEquals("ACTIVE", status("TRK-APPROVED"));
    }

    @Test
    void addsEachColumnOnlyWhenMissing() throws IOException {
        String script = new ClassPathResource("db/migration/V5__permit_registry.sql").getContentAsString(StandardCharsets.UTF_8);
        for (String column : new String[]{"permit_status", "permit_status_reason", "permit_status_changed_by", "permit_status_changed_at"}) {
            assertTrue(script.contains("column_name = '" + column + "'"), column);
        }
        assertTrue(script.contains("CREATE TABLE IF NOT EXISTS permit_flags"));
        assertTrue(script.contains("CREATE TABLE IF NOT EXISTS permit_history"));
    }

    @Test
    void flagTableStartsEmptyAndAcceptsFlags() {
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM permit_flags", Integer.class));
        db.update("INSERT INTO permit_flags (tracking_id, reason, flagged_at) VALUES (1, 'Premises closed', CURRENT_TIMESTAMP)");
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM permit_flags WHERE dismissed_at IS NULL", Integer.class));
    }

    private String status(String reference) {
        return db.queryForObject("SELECT permit_status FROM application_tracking WHERE tracking_reference = ?",
                String.class, reference);
    }

    private void tracking(long id, String reference, String status, String updatedAt) {
        db.update("INSERT INTO application_tracking (id, tracking_reference, current_status, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
                id, reference, status, Timestamp.valueOf(LocalDateTime.parse("2026-01-01T00:00")),
                Timestamp.valueOf(LocalDateTime.parse(updatedAt)));
    }

    private void history(long trackingId, String status, String by, String at) {
        db.update("INSERT INTO application_tracking_history (tracking_id, status, stage, changed_by, created_at) VALUES (?, ?, ?, ?, ?)",
                trackingId, status, status, by, Timestamp.valueOf(LocalDateTime.parse(at)));
    }
}
