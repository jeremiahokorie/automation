-- Global Admin role: run once against the portal database (MySQL 8). Safe to run again: each step only adds
-- what is missing.
--
-- 1. Creates the GLOBALADMIN role.
-- 2. Gives it every permission.
-- 3. Gives it to the earliest-created Super Admin, unless someone already holds it.
--
-- The application also creates the role and keeps its permissions complete at startup (DefaultAccessInitializer),
-- but it never gives the role to anyone: step 3 happens only here. Until it has run, nobody can manage roles,
-- permissions or system settings.
--
-- Tables and columns are the ones Hibernate uses: roles_permissions (roles_id, permissions_id) and
-- user_roles (users_id, roles_id). The older user_roles.user_id / role_id columns are not read by the application.

START TRANSACTION;

-- 1. The role
INSERT INTO roles (name, value, description)
SELECT 'Global Administrator', 'GLOBALADMIN', 'Has every permission, including roles, permissions and system settings'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE value = 'GLOBALADMIN');

SET @global_admin_role = (SELECT MIN(id) FROM roles WHERE value = 'GLOBALADMIN');

-- 2. Every permission
INSERT INTO roles_permissions (roles_id, permissions_id)
SELECT @global_admin_role, p.id
FROM permission p
WHERE p.value IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM roles_permissions rp WHERE rp.roles_id = @global_admin_role AND rp.permissions_id = p.id);

-- 3. The earliest-created Super Admin, only if nobody is a Global Admin yet. "Earliest" is the oldest created_at
--    (or create_date for accounts from before created_at existed), then the lowest id.
SET @first_super_admin = (
    SELECT u.id
    FROM `user` u
    JOIN user_roles ur ON ur.users_id = u.id
    JOIN roles r ON r.id = ur.roles_id AND r.value = 'SUPERADMIN'
    WHERE NOT EXISTS (SELECT 1 FROM user_roles x JOIN roles g ON g.id = x.roles_id WHERE g.value = 'GLOBALADMIN')
    ORDER BY COALESCE(u.created_at, u.create_date) IS NULL, COALESCE(u.created_at, u.create_date), u.id
    LIMIT 1);

INSERT INTO user_roles (users_id, roles_id)
SELECT @first_super_admin, @global_admin_role
FROM DUAL
WHERE @first_super_admin IS NOT NULL;

COMMIT;

-- Who is Global Admin now. They keep their Super Admin role in the database, but the API no longer lists it
-- for a Global Admin (User.roleValues), so they show as Global Admin only.
SELECT u.id, u.email, u.first_name, u.last_name, COALESCE(u.created_at, u.create_date) AS created
FROM `user` u
JOIN user_roles ur ON ur.users_id = u.id
JOIN roles r ON r.id = ur.roles_id AND r.value = 'GLOBALADMIN';
