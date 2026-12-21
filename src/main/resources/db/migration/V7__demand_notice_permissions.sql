-- Demand notice permissions. DN_R: view notices. DN_W: prepare, submit, issue, serve and revise notices, request
-- waivers, concessions and cancellations, record objections, and send reminders and final notices.
-- Approving and rejecting are not permissions: only super admins and global admins can, whatever their role holds.
--
-- The demand notice tables are created by Hibernate (ddl-auto=update). This migration only adds the two permissions
-- and gives them to the built-in staff roles that already exist; DefaultAccessInitializer gives them to new STAFF
-- roles, and SUPERADMIN and GLOBALADMIN get every permission at startup. Safe to run on a database that already
-- has them.

INSERT INTO permission (name, value, description)
SELECT 'Demand Notice Read', 'DN_R', 'Permission to view demand notices'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM permission WHERE value = 'DN_R');

INSERT INTO permission (name, value, description)
SELECT 'Demand Notice Write', 'DN_W', 'Permission to prepare, issue, serve and revise demand notices'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM permission WHERE value = 'DN_W');

-- Hibernate's join table for role permissions; it exists on every running database, created here only if missing
CREATE TABLE IF NOT EXISTS roles_permissions
(
    roles_id       BIGINT NOT NULL,
    permissions_id BIGINT NOT NULL
);

INSERT INTO roles_permissions (roles_id, permissions_id)
SELECT r.id, p.id
FROM roles r
         JOIN permission p ON p.value IN ('DN_R', 'DN_W')
WHERE r.value IN ('STAFF', 'ADMIN', 'SUPER_USER')
  AND NOT EXISTS (SELECT 1 FROM roles_permissions rp WHERE rp.roles_id = r.id AND rp.permissions_id = p.id);

-- Demand notice payments are stored with service_type DEMAND_NOTICE. Hibernate may have created payments.service_type
-- with a CHECK constraint listing only the application types, and ddl-auto=update never widens it, so it is dropped
-- here. The column stays VARCHAR(50) NOT NULL and the application still only writes ServiceType names.
SET @payments_check = (SELECT tc.CONSTRAINT_NAME
                       FROM information_schema.TABLE_CONSTRAINTS tc
                                JOIN information_schema.CHECK_CONSTRAINTS cc
                                     ON cc.CONSTRAINT_SCHEMA = tc.CONSTRAINT_SCHEMA AND cc.CONSTRAINT_NAME = tc.CONSTRAINT_NAME
                       WHERE tc.TABLE_SCHEMA = DATABASE()
                         AND tc.TABLE_NAME = 'payments'
                         AND tc.CONSTRAINT_TYPE = 'CHECK'
                         AND cc.CHECK_CLAUSE LIKE '%service_type%'
                       LIMIT 1);
SET @drop_check = IF(@payments_check IS NULL, 'SELECT 1', CONCAT('ALTER TABLE payments DROP CHECK `', @payments_check, '`'));
PREPARE drop_payments_check FROM @drop_check;
EXECUTE drop_payments_check;
DEALLOCATE PREPARE drop_payments_check;
