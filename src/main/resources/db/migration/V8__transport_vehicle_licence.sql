-- Ministry of Transportation: commercial vehicle licences (ServiceType TRANSPORT_VEHICLE_LICENCE and
-- TRANSPORT_VEHICLE_LICENCE_RENEWAL). TRN_R: view licences (citizens only their own). TRN_W: apply and renew.
-- TRN_A: reject. Final approval is not a permission: only super admins and global admins approve.
--
-- The licence, document and inspection columns are created by Hibernate (ddl-auto=update). This migration only adds
-- the three permissions and gives them to the built-in roles that already exist (DefaultAccessInitializer only gives
-- defaults to roles with no permissions); SUPERADMIN and GLOBALADMIN get every permission at startup. Safe to run on
-- a database that already has them.

INSERT INTO permission (name, value, description)
SELECT 'Transport Licence Read', 'TRN_R', 'Permission to view commercial vehicle licences'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM permission WHERE value = 'TRN_R');

INSERT INTO permission (name, value, description)
SELECT 'Transport Licence Write', 'TRN_W', 'Permission to apply for and renew commercial vehicle licences'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM permission WHERE value = 'TRN_W');

INSERT INTO permission (name, value, description)
SELECT 'Transport Licence Reject', 'TRN_A', 'Permission to reject commercial vehicle licence applications'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM permission WHERE value = 'TRN_A');

-- Hibernate's join table for role permissions; it exists on every running database, created here only if missing
CREATE TABLE IF NOT EXISTS roles_permissions
(
    roles_id       BIGINT NOT NULL,
    permissions_id BIGINT NOT NULL
);

-- Staff roles: all three
INSERT INTO roles_permissions (roles_id, permissions_id)
SELECT r.id, p.id
FROM roles r
         JOIN permission p ON p.value IN ('TRN_R', 'TRN_W', 'TRN_A')
WHERE r.value IN ('STAFF', 'OFFICER', 'ADMIN', 'SUPER_USER')
  AND NOT EXISTS (SELECT 1 FROM roles_permissions rp WHERE rp.roles_id = r.id AND rp.permissions_id = p.id);

-- Citizens: apply, renew and view their own
INSERT INTO roles_permissions (roles_id, permissions_id)
SELECT r.id, p.id
FROM roles r
         JOIN permission p ON p.value IN ('TRN_R', 'TRN_W')
WHERE r.value = 'USER'
  AND NOT EXISTS (SELECT 1 FROM roles_permissions rp WHERE rp.roles_id = r.id AND rp.permissions_id = p.id);

-- Licence payments are stored with the new service types. Hibernate may have created payments.service_type with a
-- CHECK constraint listing only the older types, and ddl-auto=update never widens it, so it is dropped here (V7 did
-- the same for DEMAND_NOTICE; this is a no-op where it is already gone). The column stays VARCHAR(50) NOT NULL.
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
