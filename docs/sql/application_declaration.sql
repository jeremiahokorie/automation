-- Description and declaration on every application form (feature/application-declaration).
-- MySQL 8. Hibernate (ddl-auto=update) adds these same columns when the new backend starts, so this
-- script is only needed to add them by hand beforehand. If a column already exists, that statement fails
-- with "Duplicate column name" and can be skipped. All columns are nullable: older applications have none.

-- One row per submission (renewals included): the description and the accepted declaration
ALTER TABLE application_tracking
    ADD COLUMN application_description VARCHAR(2000) NULL,
    ADD COLUMN declaration_accepted_at DATETIME(6) NULL,
    ADD COLUMN declaration_version VARCHAR(20) NULL;

-- The officer queue: the description of the current submission
ALTER TABLE inspection
    ADD COLUMN application_description VARCHAR(2000) NULL;

-- Forms without tracking keep it on their own record
ALTER TABLE certificate_of_occupancy
    ADD COLUMN application_description VARCHAR(2000) NULL,
    ADD COLUMN declaration_accepted_at DATETIME(6) NULL,
    ADD COLUMN declaration_version VARCHAR(20) NULL;

ALTER TABLE ground_rent
    ADD COLUMN application_description VARCHAR(2000) NULL,
    ADD COLUMN declaration_accepted_at DATETIME(6) NULL,
    ADD COLUMN declaration_version VARCHAR(20) NULL;

ALTER TABLE statutory_allocations
    ADD COLUMN application_description VARCHAR(2000) NULL,
    ADD COLUMN declaration_accepted_at DATETIME(6) NULL,
    ADD COLUMN declaration_version VARCHAR(20) NULL;
