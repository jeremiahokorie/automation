# Prompt for the frontend: Global Admin role

Copy everything below the line into the assistant working on the portal repository.

---

The backend now has a **Global Admin** role (value `GLOBALADMIN`) above the Super Admin. Update the portal so its menus, pages and buttons match the new rules. The backend is finished; do not change the API. First read the existing code and follow its conventions for API calls, auth, routing, guards, menus, tables, dialogs and styling. Reuse existing components and the existing permission helper; do not add a second one.

All requests need `Authorization: Bearer <token>`. Responses are wrapped as `{ status, message, data }`. Errors come back as `{ status, message }`: show `message` to the user.

## 1. Who can do what now

| Area | Global Admin | Super Admin | Others |
|---|---|---|---|
| **System Settings** page (branding: name, tagline, logo, favicon; Paystack settings, connection test) | Yes | **No (removed)** | No |
| **Roles & Permissions** page: create, edit and rename roles; create permissions; add permissions to a role | Yes | **No (removed)** | No |
| View the list of roles and permissions (`GET /auth/access/roles`, `GET /auth/access/permissions`) | Yes | Yes (read only, needed to pick a role for a user) | With `ROLE_R` |
| Give or remove a role to/from a user | Any role | Any role **except** `GLOBALADMIN` and `SUPERADMIN` | No |
| Create an admin or staff account (`POST /auth/register/admin`) | Any role, including **Super Admin** | Any role except `GLOBALADMIN` and `SUPERADMIN` | No |
| Edit or delete a Super Admin or Global Admin account | Yes | No (they can still edit their own profile) | No |
| Edit or delete other accounts | Yes | Yes | No |
| Everything else Super Admins did: final approval, fees (`/revenue`), configuration (ministries, services, local governments, wards), reports, dashboard, all applications | Yes | Yes | By permission, as before |

A Global Admin can do everything a Super Admin can, so wherever the code checks for a super admin, a global admin must also pass.

## 2. Role helpers

`roles` (from `GET /auth/me`, and as a hint in the token) can now contain `"GLOBALADMIN"`. A Global Admin's list never also shows `"SUPERADMIN"`, even when they still hold that role, because Global Admin already includes it. So a Global Admin has only `isGlobalAdmin` to tell them apart; `isSuperAdmin` must count them too.

Change the shared helpers, not the individual screens:

```ts
const isGlobalAdmin = (u) => u.roles.includes('GLOBALADMIN');
const isSuperAdmin  = (u) => isGlobalAdmin(u) || u.roles.includes('SUPERADMIN');   // was: roles.includes('SUPERADMIN')
const can = (u, ...wanted) => isSuperAdmin(u) || wanted.some(p => u.permissions.includes(p));

const TOP_ROLES = ['GLOBALADMIN', 'SUPERADMIN'];
const canManageRole = (u, roleValue) => isGlobalAdmin(u) || (isSuperAdmin(u) && !TOP_ROLES.includes(roleValue));
const canManageAccount = (u, target) =>
  target.id === u.id || isGlobalAdmin(u) || (isSuperAdmin(u) && !target.roles.some(r => TOP_ROLES.includes(r)));
```

Search the codebase for every `'SUPERADMIN'` check and make sure each one goes through `isSuperAdmin` (so Global Admins pass), except the cases below that now need `isGlobalAdmin`.

These helpers only hide things. The server is the authority: always handle a 403 by showing its `message`.

## 3. System Settings (Global Admin only)

- Show the **System Settings** menu item and route only when `isGlobalAdmin(user)`. Guard the route too: a Super Admin who opens the URL directly should see the normal "not allowed" page, not a broken form.
- No endpoints changed. `GET /api/settings/branding`, `/branding/logo` and `/branding/favicon` stay public (the portal header, login page and favicon keep working for everyone).
- Every other `/api/settings/**` call by a non-Global Admin returns **403** `"Only a global admin can manage system settings"`.

## 4. Roles & Permissions (Global Admin only)

- Show the **Roles & Permissions** page (create role, edit role, create permission, add permission to role) only to Global Admins. Guard the route.
- Those endpoints return **403** `"Only a global admin can create or change roles and permissions"` for anyone else:
  - `POST /auth/access/roles`, `PUT /auth/access/{id}`
  - `POST /auth/access/permissions`, `POST /api/auth/addPermission`
  - `POST /auth/access/roles/{roleId}/permissions/{permissionId}`
- Show `GLOBALADMIN` permissions as read only, as you already do for `SUPERADMIN`: the server always gives the Global Admin every permission.
- The Super Admin role no longer has `ROLE_W`, and its description is now "Has all permissions except managing roles, permissions and system settings". Do not hardcode either; read them from `GET /auth/access/roles`.

## 5. Manage Users

**Role chips and the Assign role control**

- Endpoints (no change): `POST /auth/access/users/{userId}/roles/{roleId}` and `DELETE /auth/access/users/{userId}/roles/{roleId}`.
- In the role picker, hide `GLOBALADMIN` and `SUPERADMIN` unless `isGlobalAdmin(user)`. Use `canManageRole(user, role.value)`.
- On a user's role chips, hide the remove button on top roles unless the signed-in user is a Global Admin.
- A Super Admin who tries anyway gets **403** `"Only a global admin can give or remove the Global Admin and Super Admin roles"`.
- Nobody can remove their own `GLOBALADMIN` role (**409** `"You cannot remove your own global admin role"`), as before for `SUPERADMIN` (**409** `"You cannot remove your own super admin role"`). Hide those buttons.
- Ask for confirmation before giving `GLOBALADMIN` ("This person will control roles, permissions and system settings") or `SUPERADMIN`.

**Create account form** (`POST /auth/register/admin`, unchanged request body)

- The role dropdown offers `SUPERADMIN` and `GLOBALADMIN` only to Global Admins. This is how a Global Admin creates new Super Admins.
- If a Super Admin sends a top role anyway the server returns **403** with the message above.
- Keep the existing confirmation before creating a Super Admin, and add the same for a Global Admin.

**Edit and Delete actions**

- Show Edit and Delete on a Super Admin or Global Admin account only when `canManageAccount(user, target)` (that is, to Global Admins; anyone can still edit their own profile).
- The server refuses the others with **403** `"Only a global admin can change or delete a global admin or super admin account"`.
- Show a "Global Admin" badge (distinct from the Super Admin badge) in the user list.

## 6. After the release

- Each signed-in user's rights change on the server immediately. Call `GET /auth/me` on page load or focus (as you already do) so menus update without signing out.
- The first Global Admin is the earliest-created Super Admin, set by a database script. Until it has run, nobody sees System Settings or Roles & Permissions. That is expected, not a frontend bug.

## 7. Check before you finish

- Signed in as a Super Admin:
  - System Settings and Roles & Permissions are gone from the menu, and their URLs show "not allowed".
  - The role picker and the create form do not offer Super Admin or Global Admin.
  - There is no Edit, Delete or role-remove button on top-admin accounts.
  - Fees, final approval, configuration, reports and user management for other accounts still work.
- Signed in as a Global Admin (with and without `SUPERADMIN` also in `roles`):
  - Every page works, including the super-admin-only ones.
  - They can create a Super Admin, and give and remove the Super Admin role.
  - They cannot remove their own Global Admin role.
- The public branding (name, logo, favicon) still shows when signed out.
