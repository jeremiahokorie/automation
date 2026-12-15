# Prompt for the frontend: Manage Users

Copy everything below the line into the assistant working on the portal repository.

---

Update the Manage Users area so a signed-in super admin can create and manage the admins and staff who run the portal. The backend is finished; do not change the API. First read the existing code and follow its conventions for API calls, auth, routing, forms, tables and styling. Reuse existing components.

All of these requests now need `Authorization: Bearer <token>`. They previously worked without it, so check every existing call. Responses are wrapped as `{ status, message, data }`.

## Who sees what

Use the `roles` and `permissions` arrays from the login token or `GET /auth/me`. See also the separate roles and permissions prompt.

| Role | Manage Users |
|---|---|
| `SUPERADMIN` | Everything |
| Anyone with the `USER_R` permission (`ADMIN` and `SUPER_USER` by default) | View the user list only |
| Everyone else | No menu item; redirect away from the route |

The server enforces these rules too and returns 403.

## Screens

1. **User list**: `GET /auth/paginated/users/{page}/{pageSize}` (page starts at 1). Each user now has `roles` (values, e.g. `["STAFF"]`) and `roleName` (for display). Show a role badge. Show the Create, Edit, Assign role and Delete actions only to super admins.
2. **Create admin or staff**: `POST /auth/register/admin`

   ```ts
   {
     email: string; password: string;      // password: at least 8 characters
     firstName: string; lastName: string;
     roleId: number;
     phoneNumber?: string; address?: string; street?: string; city?: string; zip?: string; nin?: string;
     localGovernmentId?: string; wardId?: string;
   }
   ```

   - Fill the role dropdown from `GET /auth/access/roles` (`{ id, name, value, description, permissionIds }`). Leave out `USER`: citizens register themselves.
   - Local government and ward are now optional. Send both or neither. They are required when the role value is `WARD_LEADER`.
   - Ask for confirmation before creating a `SUPERADMIN`, because that person gets full control.
   - Label the password field "Default password" and add a "Generate" button that creates a random 12-character password with `crypto.getRandomValues`. Let the super admin reveal and copy it.
   - The server emails the new user their email address, default password and a link to the portal. After saving, show "Account created. Sign-in details were sent to <email>". The server cannot tell us if the email fails to arrive, so advise the super admin to keep the password until the person has signed in. Do not store it anywhere in the browser.
3. **Edit user**: `PUT /auth/users/{id}` with the same profile fields (no password or role). Send the existing values for fields that were not edited, because blank profile fields are saved as blank. Users can edit their own profile with this endpoint too. If someone changes their own email they must sign in again. Ward leaders and representatives cannot change their own local government or ward (403); only a super admin can. Make those two fields read-only on their own profile, and keep sending the current values.
4. **Assign role**: `POST /auth/access/users/{userId}/roles/{roleId}`. This adds a role and keeps existing ones. Unlike the others, this endpoint returns the user directly, not wrapped in `data`. To remove one, use `DELETE` on the same URL.
5. **Delete user**: `DELETE /auth/admin/{id}/user`, after confirmation. Hide it on the signed-in user's own row.
6. **Roles** (super admin only): create with `POST /auth/access/roles`, edit with `PUT /auth/access/{roleId}`, body `{ name, value, description, permissionIds }`. Get the permission options from `GET /auth/access/permissions`. Preselect `permissionIds` when editing. The server converts `value` to upper case with underscores. Do not allow editing the value of `SUPERADMIN`, `SUPER_USER`, `ADMIN`, `STAFF` or `USER`.
7. **Change password** (every signed-in user): `POST /auth/users/change-password`, body `{ currentPassword, newPassword }`. The new password needs at least 8 characters and must differ from the current one. Success is a 200 with an empty body, so do not parse it as JSON. Add a link in the account menu if there is none.
8. **Forced password change at first sign-in.** `POST /auth/login` now returns `data: { token, mustChangePassword }`.
   - If `mustChangePassword` is true, store the token and go straight to a full-page "Create your new password" screen with no menu or other navigation, only a Sign out link. Ask for the default password, the new password and a confirmation.
   - Until the password is changed, the API refuses **every other request** with 403 and `{ "code": "PASSWORD_CHANGE_REQUIRED", "message": "..." }`. Handle that code in the shared API client by redirecting to this screen. This also covers page refreshes and typed URLs. Do not load any data before this check.
   - After success, continue to the dashboard with the same token; signing in again is not needed.
   - A wrong email or password at sign-in currently returns 500 with the message "Authentication failed". Show "Wrong email or password".

## Errors

Show the response's `message` next to the form.

| Status | Meaning |
|---|---|
| 400 | Missing or invalid field, wrong current password, new password same as the old one, unknown role, or a ward that does not match the local government |
| 401 | Session expired, or the account was deleted |
| 403 | Not a super admin, or `code: "PASSWORD_CHANGE_REQUIRED"` |
| 409 | Email or role already exists, deleting yourself, or deleting a user who has records |

## Check before finishing

Confirm that: a super admin can create an admin and a staff member, and both receive the email; on first sign-in they can reach only the new-password screen, even after a refresh or by typing a URL; after changing it they reach the dashboard and are not asked again; an admin sees the list without any actions; staff and citizens cannot reach the page by URL; a duplicate email shows a clear message; and citizen registration still works signed out. Then list the files you changed and anything in the API that did not match this description.
