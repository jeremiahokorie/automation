# Prompt for the frontend: show each role once and change roles safely

Copy everything below the line into the assistant working on the portal repository.

---

Fix two problems with user roles in the portal. The backend is finished; do not change the API. First read the existing code and follow its conventions for API calls, auth, tables, badges, modals, toasts and permission checks. Find the places that display a user's role and the admin screen that changes a user's roles, and change them rather than adding parallel versions.

All requests need `Authorization: Bearer <token>`.

## Background: what was wrong

1. **Roles shown twice ("USER USER").** A citizen has exactly one role, `USER`. The backend could store the same role twice for a user, and the portal showed both copies. The backend now removes the copies and returns each role once. Either the portal repeated what it was given, or it shows two fields that hold the same information: `roleName` ("User") and `roles` (`["USER"]`). With uppercase styling those read as "USER USER".
2. **Error when changing roles:** `could not execute statement [Duplicate entry '16-5' for key 'user_roles.uk_user_roles_user_role'] ...`. The admin screen sent role changes for the same user at the same time, or sent one twice (for example a double click, or one request per role fired together). The backend now handles them one at a time, and database errors come back as a plain 409 instead of SQL. The portal must still stop sending duplicate and overlapping requests.

## The data

Every user object (`GET /auth/me`, the admin user list, and the assign and remove responses) has:

```ts
type UserResponse = {
  id: number;
  firstName: string; lastName: string; email: string;
  roleName: string;     // display names joined with ", ", e.g. "User" or "Staff, Administrator"
  roles: string[];      // role values, each once, e.g. ["USER"] or ["STAFF", "ADMIN"]
  permissions: string[];
  // ...other profile fields
};
```

The token's `roles` claim holds the same values as `roles`, but it may be out of date. `GET /auth/me` is always current.

Available roles for the picker: `GET /auth/access/roles` → `{ status, message, data: { id, name, value, description, permissionIds }[] }`.

## 1. Show each role once

- Show roles from **one** field only. Use `roles` (the values) and map each value to its display name using the roles list (`value` → `name`). If that list isn't loaded, use `roleName` on its own. Never show `roleName` and `roles` side by side.
- Deduplicate before rendering anyway (`[...new Set(roles)]`), including roles read from the token. This guards against an old token issued before the fix.
- A citizen shows a single "User" badge. A user with several roles shows one badge per distinct role.
- Check every place a role is shown: the header and profile menu, the profile page, the admin user list and user details, and any role-based labels or sidebar text.

## 2. Change roles safely (super admin user screen)

Endpoints (super admin only):

- Assign: `POST /auth/access/users/{userId}/roles/{roleId}` → **the `UserResponse` itself, not wrapped** in `{ status, data }`.
- Remove: `DELETE /auth/access/users/{userId}/roles/{roleId}` → `{ status, message, data: UserResponse }`.

Both are safe to repeat: assigning a role the user already has, or removing one they don't have, changes nothing and returns the user. Removing a user's last role leaves them with `USER`. A super admin cannot remove their own `SUPERADMIN` role (409 "You cannot remove your own super admin role").

Rules:

- **One request at a time per user.** If the screen saves several changes together (e.g. a multi-select of roles followed by "Save"), work out the difference between the roles the user holds and the ones selected. Then send the assigns and removes **one after another** (`for … await`), never with `Promise.all` or `forEach(async …)`. Send nothing for roles that didn't change.
- **No double submits.** Disable the Save button, role checkboxes and remove icons while a request is running, and show a spinner. Ignore further clicks until it finishes. Make sure no `useEffect` (or StrictMode double-run) sends the request again.
- **Use the server's answer.** After each request, update the user from the response (`roles`, `roleName`, `permissions`). Use the right shape for each endpoint, as noted above. When all requests have finished, refetch the user (or the list row) so the screen matches the server. Don't add the role to local state optimistically before the response arrives.
- **Errors.** Show the response's `message`. On 409 (including "This change conflicts with existing data. Refresh and try again."), refetch the user and show the current roles, so the admin can see what is saved and try again. If a request in a sequence fails, stop the rest, refetch, and say which change didn't apply.
- After changing the signed-in user's own roles, refetch `GET /auth/me` so menus and permissions update without signing in again.

## Do not change

- Any request or response shapes, or the endpoints above.
- How permissions are checked elsewhere (`permissions` from `GET /auth/me`).

## Check before finishing

- A newly registered citizen sees a single "User" badge in the header, the profile page and the admin user list.
- A user with two roles shows two different badges, never the same one twice.
- Double-clicking Save, or quickly toggling a role, sends one request per change. The network tab shows them one after another, not overlapping.
- Selecting several roles at once and saving gives exactly the selected roles after a page refresh, with no errors.
- Assigning a role the user already has does nothing and shows no error.
- A 409 shows a readable message, and the screen shows the user's real roles afterwards.
- No SQL text ever appears in a toast or on the page.
