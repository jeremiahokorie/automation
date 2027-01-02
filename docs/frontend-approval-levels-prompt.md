# Prompt for the frontend: approval levels per service

Copy everything below the line into the assistant working on the portal repository.

---

Add **approval levels**. A global admin decides, for each service, how many people an application must pass through before final approval. Each level opens only after the one before it has approved. Build (1) a settings page for global admins, (2) a "My approvals" queue for approvers, and (3) the level progress on the application view.

The backend is finished; do not change the API. First read the existing code and follow its conventions for API calls, auth, routing, guards, menus, tables, pagination, dialogs, toasts and styling. Reuse the existing `isGlobalAdmin` and permission helpers and the existing application list, review and detail components; do not build a second set.

All requests need `Authorization: Bearer <token>`. Responses are wrapped as `{ status, message, data }`; errors are `{ status, message }`, so show `message`. Show all names and comments as plain text, never as HTML.

## How it works

- A service with **no levels** works as today: an officer reviews, then a super admin approves. Change nothing for it.
- A service **with levels**: paid → level 1 → level 2 → … → last level → status `REVIEWED` → a super admin gives final approval. The final approval is not one of the levels.
- Levels are copied onto an application when it is **paid**. Changing a service's levels does not affect applications already paid.
- Each level names a **role**. Any one holder of that role can decide it. One person can decide only one level of an application, and nobody can decide their own.
- Rejecting at any level ends the application.
- A global admin can still use the existing override, which skips the remaining levels.

## 1. Settings page: Approval levels (global admins only)

Only `isGlobalAdmin(user)` sees the menu item and page. Others get 403 "Only a global admin can manage system settings".

`GET /api/settings/approval-levels` returns every service:

```ts
data: Array<{
  serviceType: string;            // e.g. "HEALTH_FACILITY_REG"
  serviceName: string;            // e.g. "Health Facility Registration"
  ministry: string;               // e.g. "Ministry of Health"
  levels: Array<{ level: number; name: string; roleValue: string; roleName: string | null; holders: number }>;
  updatedBy: string | null;
  updatedAt: string | null;
}>
```

`GET /api/settings/approval-levels/roles` returns the roles that can be chosen: `data: Array<{ value: string; name: string; holders: number }>`. Only roles with the `INSP_R` permission are listed. Link to the existing roles page ("Need another role? Create it and give it the INSP_R permission") and the user roles page for assigning people.

`PUT /api/settings/approval-levels/{serviceType}` replaces a service's whole chain:

```json
{ "levels": [ { "name": "Desk review", "roleValue": "HEALTH_DESK" }, { "name": "Director", "roleValue": "HEALTH_DIRECTOR" } ] }
```

The array order is the approval order. `{ "levels": [] }` removes the levels. `data` is the updated service.

Page design:
- Group services by `ministry`. Show each with its level count, or "Standard review (officer, then super admin)" when empty.
- Editing a service: a list of levels with **Name** (required, 100 characters at most) and **Role** (required select), with add, remove and reorder (up/down buttons are enough). At most 20 levels. Show a fixed last row, "Final approval: Super Admin", that cannot be edited.
- The same role may be used on several levels, but each level then needs a different person: warn when a role is used more times than it has holders.
- Warn on any level with `holders: 0`: "Nobody holds this role, so applications will stop here".
- Before saving, confirm: "Applications paid from now on will follow these levels. Applications already in review are not affected."
- 400 messages start with "Level N:"; show them next to that level. Keep what was typed on any error.

## 2. My approvals

For staff with the `INSP_R` permission.

`GET /inspection/approvals/mine?page=0&size=20` returns a Spring page of applications waiting at a level the signed-in user can act on, longest waiting first (no sorting controls). `size` is 1 to 100. Empty state: "Nothing is waiting for your approval". Use `data.totalElements` for a sidebar badge if the portal uses badges.

Columns: tracking reference, applicant, service, level ("Level {approvalCurrentLevel} of {approvalTotalLevels}: {approvalCurrentLevelName}"), waiting since (`stageEnteredAt`, else `createdAt`), and **Review**, which opens the existing application review.

## 3. The application view

`InspectionResponse` gains (added only, on every inspection endpoint):

```ts
approvalTotalLevels: number | null;      // null: no levels, standard review
approvalCurrentLevel: number | null;     // null: no levels, or they have ended
approvalCurrentLevelName: string | null;
approvalCurrentRole: string | null;
```

When `approvalTotalLevels` is not null, show in lists "Level 2 of 5: Director" while `approvalCurrentLevel` is set, or "Awaiting final approval" when the status is `REVIEWED`. On the review screen, load:

`GET /inspection/{id}/approvals`

```ts
data: {
  inspectionId: number;
  totalLevels: number | null;
  currentLevel: number | null;
  canAct: boolean;                 // show Approve/Reject only when true
  steps: Array<{
    level: number; name: string; roleValue: string;
    status: 'WAITING' | 'ACTIVE' | 'APPROVED' | 'REJECTED' | 'SKIPPED';
    actedBy: string | null; comment: string | null;
    activatedAt: string | null; actedAt: string | null;
  }>
}
```

Show `steps` as a vertical timeline, ending with "Final approval (Super Admin)".

When `canAct` is true, show **Approve** and **Reject**, which call `POST /inspection/{id}/approvals`:

```json
{ "level": 2, "decision": "APPROVED", "comment": "Premises inspected" }
```

Send `level` as the `currentLevel` you are showing. `comment` is optional to approve, **required to reject**, 500 characters at most. Disable the buttons while the request runs. The response is the updated progress; refresh the application and the queue.

Errors: 400 (comment or decision), 402 (not paid), 403 (your role cannot decide this level, or it is your own application), 404, 409 (already decided, moved to another level, or you already decided a level). On 409 show `message` and reload.

## Changes to existing actions

For an application with `approvalTotalLevels` not null:
- Hide the officer's "Mark reviewed / verify / under review" actions everywhere, including the ministry-specific review buttons (for example the vehicle licence "review"). `PUT /inspection/{id}/status` and those endpoints answer 409 for them.
- Show the super admin's **Approve** only when `approvalCurrentLevel` is null and status is `REVIEWED`.
- Show the ordinary **Reject** only to a super admin, or while a level is active to a holder of `approvalCurrentRole` (prefer the level Reject above).
- The Pending approvals page is unchanged; applications still in their levels count as "Waiting on an officer", so rename that tile to "Waiting on review".

The applicant's tracking history gains stages `LEVEL_1_APPROVED`, `LEVEL_2_APPROVED`, …; label them "Approval level N passed".

## Check before you finish

- Only global admins see the settings page.
- A five-level service moves one level at a time, and Approve appears only for the current level's role.
- The super admin cannot approve before the last level has.
- Services without levels behave exactly as before.
