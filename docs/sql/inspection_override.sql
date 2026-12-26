-- Global admin override and stage timing on inspection (feature/inspection-override).
-- MySQL 8. Hibernate (ddl-auto=update) adds these same columns when the new backend starts, so this script is
-- only needed to add them by hand beforehand. If a column already exists, that statement fails with
-- "Duplicate column name" and can be skipped. All are nullable; stage_entered_at is not backfilled.
ALTER TABLE inspection
    ADD COLUMN stage_entered_at DATETIME(6) NULL,
    ADD COLUMN overridden_at DATETIME(6) NULL,
    ADD COLUMN overridden_by VARCHAR(255) NULL,
    ADD COLUMN override_reason VARCHAR(500) NULL;
