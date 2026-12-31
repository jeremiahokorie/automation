-- PostgreSQL: gives the first Global Admin role to an account that already exists. Register the account in the portal
-- first, so its password is hashed by the application, then run this once:
--   psql "<connection>" -v email="person@example.com" -f docs/sql/postgres_first_global_admin.sql
-- It does nothing if a Global Admin already exists or the email is not registered. On MySQL use global_admin_role.sql.

insert into user_roles (users_id, roles_id)
select u.id, r.id
from "user" u
         join roles r on r.value = 'GLOBALADMIN'
where lower(u.email) = lower(:'email')
  and not exists (select 1 from user_roles x where x.roles_id = r.id);

-- Who is Global Admin now
select u.id, u.email
from "user" u
         join user_roles ur on ur.users_id = u.id
         join roles r on r.id = ur.roles_id and r.value = 'GLOBALADMIN';
