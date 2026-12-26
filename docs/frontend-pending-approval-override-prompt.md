# Prompt for the frontend: pending approvals and the global admin override

Copy everything below the line into the assistant working on the portal repository.

---

Add a **Pending approvals** page for global admins. It lists the applications that are paid and not yet decided, shows how long each has waited, and lets a global admin **approve or reject one in a single step** (an *override*) with a reason. Also show the new override and waiting-time fields wherever applications are shown to staff.

The backend is finished; do not change the API. First read the existing code and follow its conventions for API calls, auth, routing, guards, menus, tables, pagination, dialogs, toasts and styling. Reuse the existing permission helper (`isGlobalAdmin`, from the Global Admin work) and the existing inspection list and detail components; do not build a second set.

All requests need `Authorization: Bearer <token>`. Responses are wrapped as `{ status, message, data }`; errors are `{ status, message }`, so show `message`.

## Who sees it

Only **global admins** (`isGlobalAdmin(user)`, that is `roles` from `GET /auth/me` includes `"GLOBALADMIN"`). Super admins who are not global admins, officers and everyone else must not see the menu item, the page or the override button. The backend refuses them with **403** and the message "Only a global admin can see or override applications pending approval"; if that happens anyway (for example the role was just removed), show the message and leave the page.

Add "Pending approvals" to the staff sidebar for global admins, with `data.total` from the summary as a badge if the portal shows badges elsewhere.

## What "pending" means

An application is pending when its payment is confirmed (or it is from before online payment) **and** it has not been decided: status `PENDING`, `UNDER_REVIEW`, `REVIEWED` or `VERIFIED`. Applications awaiting payment and decided ones (`APPROVED`, `REJECTED`, `CANCELLED`) are never in the list. The backend applies this rule; do not filter again.

## The summary

`GET /inspection/pending-approval/summary`

```ts
data: { total: number; waitingOnOfficer: number; waitingOnSuperAdmin: number }
```

Show three tiles or tabs at the top of the page: **All** (`total`), **Waiting on an officer** (`waitingOnOfficer`: status `PENDING` or `UNDER_REVIEW`) and **Waiting on a super admin** (`waitingOnSuperAdmin`: `REVIEWED` or `VERIFIED`). Choosing one filters the list below. Reload the summary after every override.

## The list

`GET /inspection/pending-approval?page=0&size=20&waitingOn=`

- `page` is zero-based; `size` is 1 to 100 (default 20).
- `waitingOn` is `OFFICER`, `SUPERADMIN`, or left out for all. Anything else is a 400.
- `data` is a Spring page: `{ content: InspectionResponse[], totalElements, totalPages, number, size }`.
- The order is already **longest waiting first**. Do not offer sorting.

Columns: tracking reference, applicant, service (`sourceService`) and type (`applicationType`), status, payment, **waiting since**, and an **Override** action. Show the description (`description`) in the row details or the review panel.

**Waiting since** is `stageEnteredAt`, falling back to `createdAt` when it is null (older applications). Show it as a relative time ("3 days") with the full date and time on hover, and highlight rows waiting more than 7 days if the portal has a warning style. Dates are ISO date-time strings without a timezone (for example `2026-12-26T09:15:30`); treat them as server-local time, as the rest of the portal does.

Show an empty state ("No applications are waiting for approval") when `content` is empty.

## The override

`POST /inspection/{id}/override`

```json
{ "decision": "APPROVED", "reason": "Inspected in person, every document is in order" }
```

Open a dialog from the row's **Override** action:

1. The application's reference, applicant, service, current status and description, for context.
2. **Decision**: two clearly separated choices, **Approve** and **Reject**. Nothing chosen by default.
3. **Reason**: required text area, 10 to 500 characters, with a character counter.
4. A plain warning above the confirm button: "This decides the application now, without the usual officer review. Approving issues the permit and emails the applicant." (For a rejection, the last sentence is "The applicant is told it was rejected.")
5. The confirm button reads **Approve now** or **Reject now** to match the choice, and is disabled while the request is in flight.

Validate before sending, with these messages under the fields:
- No decision: "Choose to approve or reject"
- Reason empty: "Give the reason for overriding"
- Reason under 10 characters (after trimming): "Give the reason for overriding in at least 10 characters"
- Reason over 500 characters: "The reason must be 500 characters or fewer"

Send the reason trimmed.

On **200**, `data` is the updated `InspectionResponse` (status `APPROVED` or `REJECTED`, `overridden: true`). Close the dialog, show a toast ("Application approved by override" or "Application rejected by override"), remove the row from the list, and reload the summary.

Errors keep the dialog open with what was typed, and show `message`:
- **400**: the reason or decision messages above, or "The decision must be APPROVED or REJECTED".
- **402** "This request has not been paid for, so it cannot be authorised or overridden".
- **404** "Application not found".
- **409** "This application has already been decided" (someone else decided it meanwhile): show the message, close the dialog, and reload the list and summary.
- **403**: see "Who sees it".

## The new fields on applications

`InspectionResponse` gains these fields (only added; nothing renamed). They are on every inspection endpoint: the new list, `GET /inspection/pending-inspection`, `GET /inspection/paginated/inspection`, `GET /inspection/paginated/inspection/{offset}/{pageSize}` and the status update responses.

```ts
stageEnteredAt: string | null;   // when it reached its current stage; null on older applications
overridden: boolean;             // true when a global admin decided it by override
overriddenAt: string | null;
overriddenBy: string | null;     // the global admin's name
overrideReason: string | null;
```

Wherever staff see an application (the inspection lists and detail views), when `overridden` is true show an **Overridden** badge next to the status, and in the details "Overridden by {overriddenBy} on {overriddenAt}: {overrideReason}". Show `stageEnteredAt` as "In this stage since …" when it is not null. Show text as plain text, never as HTML.

The applicant's tracking page needs no change: its history already shows the decision, with the stage `OVERRIDE_APPROVED` or `OVERRIDE_REJECTED`. If the portal maps stage names to labels, add "Approved by override" and "Rejected by override".

## What does not change

The normal officer and super admin flow (`PUT /inspection/{id}/status`) is unchanged. In particular, approving still needs an officer's review first, for everyone including global admins. Do not add an override option there; the override is only on the Pending approvals page.

## Check before you finish

- Only global admins see the menu item, the page and the override.
- The tiles' counts match the list, and choosing a tile filters it.
- The list shows the longest-waiting application first, with the waiting time.
- An override needs a decision and a 10 to 500 character reason, and on success the row leaves the list and the counts update.
- A 409 reloads the list; other errors keep the dialog open with what was typed.
- Overridden applications show the badge and the reason in the staff views.
