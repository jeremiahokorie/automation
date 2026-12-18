# Prompt for the frontend: permit registry, flags, suspension and revocation

Copy everything below the line into the assistant working on the portal repository.

---

Add a **Permit Registry** for staff: a list of every permit and licence the portal has issued, where officers can flag one for review and a super admin can dismiss flags, suspend, reinstate or revoke it. Also show applicants when their permit is suspended or revoked. The backend is finished; do not change the API. If parts of this already exist in the portal, check them against this contract and fix any differences instead of building a second version. First read the existing code and follow its conventions for API calls, auth, routing, sidebar items, tables, filters, pagination, badges, modals, toasts and permission checks (the portal already hides actions using the `roles`/`permissions` from `GET /auth/me`).

All requests need `Authorization: Bearer <token>`. Responses are wrapped as `{ status, message, data }`. Errors come back as `{ status, message }`: show `message` to the user. Dates are ISO strings without a time zone (Nigerian time); show them as e.g. "10 Jan 2026, 09:00".

## Who can do what

| Action | Who | Show it when the user has |
|---|---|---|
| See the registry and a permit's details | officers and super admins | `ROLE_SUPERADMIN`, `INSP_W` or `INSP_A` |
| Flag a permit | officers and super admins | same |
| Dismiss flags; suspend, reinstate, revoke | super admin only | `ROLE_SUPERADMIN` |

Hide what the user can't do. The backend refuses anyway with 403 and these messages: "Only a super admin can suspend, reinstate or revoke a permit", "Only a super admin can dismiss flags".

## Types

```ts
type PermitStatus = "ACTIVE" | "SUSPENDED" | "REVOKED";
type PermitAction = "ISSUED" | "FLAGGED" | "FLAG_DISMISSED" | "SUSPENDED" | "REINSTATED" | "REVOKED";
type ServiceType = "COMMERCE_BUSINESS" | "COMMERCE_BUSINESS_RENEWAL" | "BASEPA_ENV" | "BASEPA_ENV_RENEWAL"
  | "SCHOOL_REG" | "LESSON_CENTRE_REG" | "HEALTH_FACILITY_REG" | "RESEARCH_ETHICS" | "LANDS_CUSTOMARY" | "LANDS_STATUTORY";

type PermitRecord = {
  trackingReference: string;      // "TRK-…", the permit's ID in every URL below
  serviceType: ServiceType;
  serviceName: string;            // e.g. "Business Registration"; display this, not serviceType
  holderName: string | null;      // business, school, centre, facility, ASEPA applicant, land applicant…
  applicantEmail: string;
  issuedAt: string;
  status: PermitStatus;
  statusReason: string | null;    // why it was suspended or revoked
  statusChangedBy: string | null; // display name
  statusChangedAt: string | null;
  flagCount: number;              // open flags only
  latestFlag: { reason: string; flaggedBy: string; flaggedAt: string } | null;  // newest open flag
  history?: { action: PermitAction; reason: string | null; by: string; at: string }[];  // details only, newest first
};
```

Status badges: ACTIVE green, SUSPENDED amber, REVOKED red. Flag badge: show `flagCount` (e.g. a red dot with the number) when it's above 0.

## 1. Registry page (`/admin/permits` or the portal's equivalent)

`GET /api/permits?page=0&size=10&status=&serviceType=&flagged=&search=`

- `page` is zero-based; `size` defaults to 10 (maximum 100). Leave out any filter that isn't set.
- `status`: ACTIVE, SUSPENDED or REVOKED. `serviceType`: a ServiceType. `flagged=true` only permits with open flags; `flagged=false` only those without.
- `search` matches holder name, applicant email or tracking reference (partial, any case). Debounce it (about 300 ms) and go back to page 0 when it or any filter changes.
- `data` is a Spring page: `{ content: PermitRecord[], totalElements, totalPages, number, size }`. Newest issue first.
- An unknown `status` or `serviceType` returns 400; build the dropdowns from the lists above so that can't happen.

Table columns: Reference, Permit (serviceName), Holder (holderName, or "—"), Applicant email, Issued, Status badge, Flags (count with the latest flag's reason as a tooltip). Row click opens the details page. Filters above the table: search box, Status, Permit type (use `serviceName`-style labels), and a "Flagged only" toggle. Keep the filters and page in the URL query so the view survives a refresh and the back button.

Empty state: "No permits match these filters." Loading and error states as elsewhere in the portal.

## 2. Permit details (`/admin/permits/:trackingReference`)

`GET /api/permits/{trackingReference}` → `PermitRecord` with `history`. 404 "Permit not found" → show the message and a link back to the registry.

Show:
- Header: holderName, serviceName, reference, status badge. If SUSPENDED or REVOKED, a coloured banner with `statusReason`, `statusChangedBy` and `statusChangedAt`.
- Details: applicant email, issued date.
- Open flags: if `flagCount > 0`, a panel with the latest flag (reason, flagged by, date) and "N open flags".
- History: a timeline of `history` (newest first) with action label, reason, who and when. Labels: ISSUED "Permit issued", FLAGGED "Flagged", FLAG_DISMISSED "Flags dismissed", SUSPENDED "Suspended", REINSTATED "Reinstated", REVOKED "Revoked".
- "Download permit" using the existing `GET /api/tracking/{trackingReference}/permit`. Staff can download a suspended or revoked permit; it comes back stamped SUSPENDED/REVOKED.

Actions (buttons in the header; every action returns the updated `PermitRecord` without `history`, so refetch the details afterwards to refresh the timeline):

### Flag (officers and super admins; hidden when REVOKED)
`POST /api/permits/{ref}/flags` `{ "reason": string }`
- Modal with a textarea: required, 10–500 characters (show a counter). 400 if outside that; 409 "This permit has been revoked".

### Dismiss flags (super admin; only when `flagCount > 0`)
`POST /api/permits/{ref}/flags/dismiss` `{ "reason"?: string }`
- Confirm modal with an optional note (max 500). Dismisses every open flag. 409 "This permit has no open flags" → refresh.

### Suspend / Reinstate / Revoke (super admin)
`PUT /api/permits/{ref}/status` `{ "status": PermitStatus, "reason"?: string }`
- ACTIVE: show **Suspend** and **Revoke**. SUSPENDED: show **Reinstate** (sends `ACTIVE`) and **Revoke**. REVOKED: no actions; it is final.
- Suspend and Revoke need a reason (required, max 500; the backend returns 400 without one). Reinstate takes an optional note.
- Revoke: a stronger confirmation ("This can't be undone. The holder can no longer download or use this permit.") with a red button.
- Suspending or revoking closes any open flags. The holder is emailed for every change; say so in the modal ("The holder will be emailed").
- 409 cases: "This permit has been revoked and cannot be changed", "This permit is already suspended/active" → show the message and refresh.

Disable buttons while a request runs, and show a success toast ("Permit suspended", etc.).

## 3. Applicant side (my applications and application details)

`GET /api/tracking/my-applications` and `GET /api/tracking/{ref}` now also return `permitStatus` (`PermitStatus | null`) and `permitStatusReason`. `permitAvailable` is false while a permit is SUSPENDED or REVOKED.

- Only show "Download permit" when `permitAvailable` is true (this may already be the case).
- When `permitStatus` is SUSPENDED: an amber notice "Your permit has been suspended" with `permitStatusReason`, and that it can't be downloaded or used until it is reinstated.
- When REVOKED: a red notice "Your permit has been revoked" with the reason, and that it is no longer valid.
- If a download is attempted anyway, the API answers 403 "This permit has been suspended" / "This permit has been revoked": show that message.

## 4. Verification

- `PUT /business/{businessNumber}/verify` (staff) now also returns `permitStatus` (`PermitStatus | null`) and `permitValid` (boolean). Wherever the result is shown, show "Valid permit" only when `permitValid` is true; otherwise show the permit status (e.g. "Permit suspended") in amber/red.
- `GET /api/global/verify/{documentNumber}`: for a suspended or revoked business permit it answers HTTP 404 with `data.verified = false`, `data.status = "SUSPENDED"` or `"REVOKED"` and `data.message` like "This permit has been suspended and is not valid". When `data.status` is one of those, show "Found, but not valid: suspended/revoked" with `data.holderName`, instead of "Document not found".

## Navigation

Add "Permit Registry" to the staff sidebar for users who can see it (section 1's permissions), with the number of flagged permits as a badge if the portal does that elsewhere (`GET /api/permits?flagged=true&size=1` → `data.totalElements`).

## Do not change

- Any other request or response shapes.
- The existing download endpoint and how other pages use `permitAvailable`.

## Check before finishing

- An officer sees the registry, can filter by each filter and search, and can flag a permit (short reasons are refused). A citizen never sees the menu item, and the API refuses them.
- An officer doesn't see Dismiss, Suspend, Reinstate or Revoke.
- A super admin can dismiss flags, suspend (flags close), reinstate, and revoke; after revoking no actions remain.
- The timeline shows each step newest first.
- The applicant of a suspended permit sees the notice and no download button; after reinstating they can download again.
- Business verification shows a suspended permit as not valid.
- No new console errors; pagination, filters and search survive a page refresh.
