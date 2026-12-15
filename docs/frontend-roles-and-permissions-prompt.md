# Prompt for the frontend: roles and permissions

Copy everything below the line into the assistant working on the portal repository.

---

Update the portal so that menus, pages and buttons follow the signed-in user's permissions. The backend is finished; do not change the API. First read the existing code and follow its conventions for API calls, auth state, routing and components. If a Manage Users area already exists, extend it.

## How access works

- Every account has one or more **roles**, and each role has **permissions**. The server checks permissions on each request and returns 403 if one is missing. Hiding things in the browser is only for convenience.
- `SUPERADMIN` can do everything.
- **Anyone who registers on the portal automatically gets the `USER` role.** Do not send a role when registering; the server ignores it. Only a super admin can give other roles.
- Changes made by a super admin apply on the server immediately, without signing in again.

## 1. Auth state

- The login token now contains `roles: string[]` and `permissions: string[]`.
- The token keeps the old values until the next sign-in, so treat it as a first guess. Call **`GET /auth/me`** after sign-in, on page load and after any 403, and use its answer: `data: { id, firstName, lastName, email, ..., roleName, roles: string[], permissions: string[] }`.
- If login returned `mustChangePassword: true`, show the new-password screen first; `/auth/me` returns 403 with `code: "PASSWORD_CHANGE_REQUIRED"` until the password is changed.

Create one helper and use it everywhere instead of comparing role names:

```ts
const can = (...wanted: string[]) =>
  user.roles.includes('SUPERADMIN') || wanted.some(p => user.permissions.includes(p));
```

Add a route guard that uses it and shows a "You do not have access to this page" screen.

## 2. What to show

| Area or action | Show when |
|---|---|
| Apply for or renew a business registration | `can('BUS_REG_W')` |
| Apply for or renew an environment permit | `can('ENV_W')` |
| Apply for a Certificate of Occupancy | `can('COO_W')` |
| Apply for customary / statutory land | `can('CUST_ALLOC_W')` / `can('STAT_ALLOC_W')` |
| Health, education and Abia ID applications, My Applications, payments | Any signed-in user |
| Inspections and review queue | `can('INSP_R')` |
| Change an inspection's status | `can('INSP_W', 'INSP_A')` |
| Reject a business / environment application | `can('BUS_REG_A')` / `can('ENV_A')` |
| **Final approval that issues a permit or licence** | `roles.includes('SUPERADMIN')` only |
| Approve or reject a Certificate of Occupancy / statutory allocation / ground rent | `can('COO_A')` / `can('STAT_ALLOC_A')` / `can('GR_A')` |
| View / add ground rent records | `can('GR_R')` / `can('GR_W')` |
| Admin dashboard | `can('DASH_ACCESS')` |
| Reports covering everyone (others see only their own) | `can('REPORT_GEN')` |
| Fees, local governments, wards, business types | `can('SYS_CFG')` |
| Create / delete ministries, create services | `can('MDA_W')` / `can('MDA_D')`, `can('SVC_W')` |
| View the user list | `can('USER_R')` |
| Create, delete, assign or remove roles, edit roles and permissions | `roles.includes('SUPERADMIN')` only |

Lists such as `GET /business/businesses` return everyone's records to people with `INSP_R` and only their own to everyone else. Do not filter in the browser.

Default permissions: `USER` can apply and see their own records; `STAFF` can review and reject applications and see all reports; `ADMIN` and `SUPER_USER` can also see the user list; `ADMIN` can also manage fees, local governments and wards. A super admin can change these, so never hardcode them.

## 3. Registration

`POST /auth/register`, no token needed, same fields as before. It now:

- needs a valid email and a password of at least 8 characters (400). Validate both in the form.
- returns **409** when the email is already registered (it was 500). Show "An account with this email already exists" with a link to sign in.
- returns the new user with `roles: ["USER"]` and their `permissions`.

Only these calls work signed out: login, registration, requesting a password reset, and reading ministries (`GET /auth/mda`, `GET /auth/{id}/services`), local governments and wards (`GET /local-governments`, `GET /local-governments/{id}`, `GET /wards/local-governments/{lgaId}/wards`) and fees (`GET /revenue/all`). **Send `Authorization: Bearer <token>` with everything else**, and check the existing calls, because several used to work without it.

## 4. Roles in Manage Users (super admin only)

- **Assign a role**: `POST /auth/access/users/{userId}/roles/{roleId}`. It is added to the roles the user already has. Returns the user directly, not wrapped in `data`.
- **Remove a role** (new): `DELETE /auth/access/users/{userId}/roles/{roleId}`. Returns the updated user in `data`. Someone whose last role is removed becomes a `USER`. Removing your own `SUPERADMIN` role returns 409; hide that button.
- Show the user's roles as chips with a remove button, and ask for confirmation before removing one or before giving `SUPERADMIN`.
- **Edit a role's permissions**: `PUT /auth/access/{roleId}`, body `{ name, value, description, permissionIds }`. `permissionIds` replaces the whole list, so send every ticked permission. Show the options from `GET /auth/access/permissions` as checkboxes grouped by the start of `value` (Business `BUS_REG`, Environment `ENV`, Land `COO`/`CUST_ALLOC`/`STAT_ALLOC`/`GR`, Inspections `INSP`, Ministries `MDA`/`SVC`, Users `USER`/`ROLE`, System `SYS_CFG`/`DASH_ACCESS`/`REPORT_GEN`/`AUDIT_LOGS`).
- Warn before saving the `USER` role: it affects every citizen. Make the `SUPERADMIN` permissions read-only.
- A role saved with no permissions at all can do almost nothing, so ask for at least one. A built-in role left empty gets its default permissions back when the server restarts.

## 5. Downloads

`GET /api/environment/{id}/permit` was public and now needs the token. It, `GET /business/{number}/permit` and the Certificate of Occupancy download now work only for the applicant and for staff. Download with an authenticated request and open the result as a blob; a plain `<a href>` will fail.

## Errors

| Status | What to do |
|---|---|
| 401 | Sign in again |
| 403 with `code: "PASSWORD_CHANGE_REQUIRED"` | Go to the new-password screen |
| Any other 403 | Refresh `/auth/me`, then show "You do not have access". Do not sign the user out. If there is no token, go to sign in |
| 400, 409 | Show the response's `message` |

## Check before finishing

Confirm that: a newly registered person can apply and sees no staff or admin menus; staff can review but have no final approval button; an admin can open Fees but not create users; assigning or removing a role changes the menus after a refresh without signing in again; unticking a permission hides the matching action; typing a restricted URL shows the no-access page; and registration, including its local government and ward lists, works signed out. Then list the files you changed and anything in the API that did not match this description.
