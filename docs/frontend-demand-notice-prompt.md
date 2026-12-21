# Prompt for the frontend: Demand Notices

Copy everything below the line into the assistant working on the portal repository.

---

Add a **Demand Notices** module to the portal: the staff area, the approvals area for super admins and global admins, and a **My Demand Notices** area for payers. The backend is finished; do not change the API. First read the existing code and follow its conventions for API calls, auth, routing, guards, menus, tables, forms, dialogs, toasts, status badges and styling. Reuse existing components, including:
- the permission helper (`can(user, ...)`, `isSuperAdmin(user)`, which now includes global admins);
- the Paystack checkout and callback handling already used for application payments.

All requests need `Authorization: Bearer <token>`. Responses are wrapped as `{ status, message, data }`. Errors come back as `{ status, message }`: show `message` to the user. Pages come back as Spring pages: `{ content, totalElements, totalPages, number, size }`. Dates are ISO strings; money values are numbers in naira (format them as ₦1,234.56).

## 1. What a demand notice is

A demand notice is a bill to a payer for one or more **liabilities**. Each liability has:
- an MDA and a revenue item;
- the period it covers;
- the **legal basis** (the law and section that impose it);
- principal, penalty and interest.

There are two kinds:
- `STANDARD`: one MDA.
- `CONSOLIDATED` (a **CDN**): bundles liabilities of several MDAs or revenue items into one bill. Label it "Consolidated Demand Notice (CDN)".

The process exists so that every notice can be defended legally. The portal must show each step clearly and never hide the dates.

**Lifecycle** (`status`):

| Status | Meaning | Badge |
|---|---|---|
| `DRAFT` | Being prepared by staff | grey |
| `PENDING_APPROVAL` | Waiting for a super admin or global admin | amber |
| `REJECTED` | Sent back with a note; staff can edit and resubmit | red |
| `APPROVED` | Ready to issue | blue |
| `ISSUED` | Numbered and sent to the payer; not yet served | navy |
| `SERVED` | Delivered to the payer; the payment and objection periods are running | navy |
| `PART_PAID` | Some money received | teal |
| `SETTLED` | Nothing more is owed | green |
| `CANCELLED` | Withdrawn (closed) | dark grey |
| `SUPERSEDED` | Replaced by a revised notice (closed); link to `supersededBy` | dark grey |

Also show `overdue: true` as a red "Overdue" tag. Show `enforcementStage` (`REMINDER`, `FINAL_NOTICE`, `ENFORCEMENT`) as an escalation tag.

## 2. Who can do what

| Action | Who | Check in the UI |
|---|---|---|
| View notices, dashboard, history, PDFs | Staff with `DN_R` or `DN_W` | `can(user, 'DN_R', 'DN_W')` |
| Create, edit, submit, **issue**, record service, revise, request waiver, concession or cancellation, record a written objection, send reminder or final notice | Staff with `DN_W` | `can(user, 'DN_W')` |
| **Approve or reject** notices; approve or reject waivers, concessions and cancellations; decide objections; authorise enforcement | Super admins and global admins only | `isSuperAdmin(user)` |
| See own notices, download, pay, object | Any signed-in payer | signed in |

Two rules matter for the UI:
- **Nobody decides on their own work.** A super admin cannot approve or reject a notice they prepared or submitted, or an adjustment they requested. The server returns **403** "You cannot decide on something you prepared or requested. Another super admin must decide".
- **The server sends `actions`.** Every notice detail response has an `actions` array listing what the signed-in user may do next. **Show buttons from `actions`, not from your own status logic.** Possible values: `EDIT`, `SUBMIT`, `APPROVE`, `REJECT`, `ISSUE`, `RECORD_SERVICE`, `REVISE`, `REQUEST_WAIVER`, `REQUEST_CONCESSION`, `REQUEST_CANCELLATION`, `RECORD_OBJECTION`, `SEND_REMINDER`, `SEND_FINAL_NOTICE`, `AUTHORISE_ENFORCEMENT`, and for payers `PAY` and `OBJECT`.

The server still checks everything. A refused decision returns **403** "Only a super admin or global admin can make this decision on a demand notice".

## 3. Menu and routes

- **Demand Notices** (staff, `DN_R`/`DN_W`): Dashboard, All Notices, New Notice.
- **Approvals → Demand Notices** (super admins only), with three tabs:
  - Notices: list filtered by `status=PENDING_APPROVAL`.
  - Waivers & Cancellations: `GET /api/demand-notices/adjustments/pending`.
  - Objections: `GET /api/demand-notices/objections/pending`.
  - Show a count badge from the dashboard (`pendingApprovals + pendingAdjustments + pendingObjections`).
- **My Demand Notices** (every signed-in user): show the item only if the list is non-empty, or always under the payer's account menu, whichever matches the portal's style.

Guard each route as well as hiding the menu item.

## 4. Staff screens

### 4.1 Dashboard: `GET /api/demand-notices/dashboard`

```ts
{ countsByStatus: Record<Status, number>, overdue: number, pendingApprovals: number,
  pendingAdjustments: number, pendingObjections: number,
  byMda: { mdaId, mdaName, notices, billed, reduced, paid, outstanding }[] }
```

Show status count cards (clicking one opens the filtered list), an Overdue card, and a per-MDA table of billed, reduced (waivers and concessions), paid and outstanding. `byMda` covers issued, served, part-paid and settled notices.

### 4.2 List: `GET /api/demand-notices?page=0&size=10&status=&type=&payerId=&mdaId=&overdue=true&search=`

`search` matches the notice number, payer name, email or ABSIN. Each row is:

```ts
{ id, noticeNumber /* null until issued: show "Draft #id" */, type, status, revisionNumber, payerName, payerEmail,
  mdaNames: string[], total, reduced, paid, balance, currency, createdAt, issuedAt, servedAt, dueDate, overdue,
  enforcementStage }
```

Add filters for status, type, MDA (`GET /auth/mda`), "Overdue only", and the search box. Columns: number, payer, MDAs (as chips; a CDN has several), total, balance, status, due date (red if overdue).

### 4.3 Create and edit: `POST /api/demand-notices`, `PUT /api/demand-notices/{id}`

Only while `actions` includes `EDIT`. The body is the same for both:

```ts
{ payerId: number, businessId?: number, type: 'STANDARD' | 'CONSOLIDATED',
  payerAddress?: string,   // address the notice will be served at; empty uses the business or profile address
  notes?: string,          // internal, never shown to the payer
  lines: { mdaId, revenueHeadId, description?, legalBasis, periodFrom, periodTo,   // dates as YYYY-MM-DD
           principal, penalty?, interest? }[] }   // 1 to 50 lines; amounts with at most 2 decimals
```

- **Payer picker:** `GET /api/demand-notices/payers?search=...` (at least 3 characters; name, email, ABSIN, phone or NIN; up to 20 results `{ id, name, email, phone, absin, address }`). Debounce it. Show name, email and ABSIN in each option. Prefill the address field (editable) from `address`.
- **Business (optional):** a notice can be addressed to one of the payer's registered businesses. Use the existing business list for that user if the portal has one; otherwise leave this field out.
- **Type:** a toggle with short help text:
  - "Standard: one MDA."
  - "Consolidated (CDN): several MDAs or revenue items on one bill."
  - If Standard is chosen, lock every line to the first line's MDA.
- **Liabilities table:** one row per line.
  - MDA: `GET /auth/mda`.
  - Revenue item: `GET /api/demand-notices/revenue-items?mdaId={mdaId}`, loaded when the MDA changes. It returns `{ id, name, revenueHeadCode, mdaIds }[]`: only the items that can be billed for that MDA, sorted by name. Clear the revenue item when the MDA changes.
  - Period from and to, legal basis (required, with the placeholder "e.g. Revenue Administration Law 2020, s.12"), description, principal, penalty and interest.
  - Show the line total and a running grand total. Add and remove rows.
- Errors to show next to the form:
  - 400 "A standard notice is for one MDA…"
  - 400 "A consolidated notice must bundle…"
  - 400 "… is not collected by …"
  - 400 "Liabilities 1 and 2 bill … for overlapping periods"
  - 400 "The payer has no address on record…" (focus the address field)
- **Save draft** and **Save and submit**. Submit is `POST /api/demand-notices/{id}/submit`. On submit the server may return **409** "Liability 1 is already billed to this payer on DN-2026-000012 (…). Revise that notice instead". Show it with a link to search for that notice.

### 4.4 Notice detail: `GET /api/demand-notices/{id}`

```ts
{ id, noticeNumber, type, status, payerId, payerName, payerAddress, payerEmail, payerPhone, payerAbsin,
  businessId, businessName, revisionNumber, revisionOf: {id, noticeNumber} | null, revisionReason,
  supersededBy: {id, noticeNumber} | null,
  lines: { lineNo, mdaId, mdaName, revenueHeadId, revenueHeadCode, revenueHeadName, description, legalBasis,
           periodFrom, periodTo, principal, penalty, interest, total, waived, conceded, paid, balance }[],
  total, reduced, paid, balance, currency, notes, createdBy, createdAt, submittedAt, decidedBy, decidedAt,
  decisionNote, issuedBy, issuedAt,
  service: { servedAt, method, servedTo, servedBy, proof, recordedBy } | null,
  dueDate, objectionDeadline, enforceableFrom, overdue, enforcementStage, finalNoticeDeadline,
  closedAt, closedReason, documentSha256,
  adjustments: { id, type, status, amount, lineNo, reason, legalBasis, requestedBy, requestedAt,
                 decidedBy, decidedAt, decisionNote }[],
  objections: { id, status, grounds, receivedOn, filedByPayer, recordedBy, recordedAt,
                decidedBy, decidedAt, decisionNote }[],
  payments: { source: 'ONLINE' | 'CARRIED_FORWARD', reference, amount, excess, receivedAt }[],
  actions: string[] }
```

Lay it out as:
1. **Header:** number (or "Draft"), type, status badge, Overdue and escalation tags, and buttons from `actions`.
2. **Payer.**
3. **Liabilities table**, with a "Paid / waived / conceded / balance" column group. Footer rows: total, less waivers and concessions, less paid, **balance**.
4. **Key dates timeline:** created, submitted, approved or rejected (with note), issued, served, **due date**, **objection deadline**, **enforceable from**, final notice deadline, closed.
5. **Tabs:**
   - Payments: show `excess > 0` as "Overpaid ₦x: refund due".
   - Waivers & Cancellations.
   - Objections.
   - History (§4.9).
6. **Links:**
   - A revision shows "Revision n of {revisionOf.noticeNumber}: {revisionReason}".
   - A superseded notice shows a banner "Replaced by {supersededBy.noticeNumber}" with a link.
7. **Document:** "Download PDF" from `GET /api/demand-notices/{id}/document` (a PDF; open it in a new tab). Show `documentSha256` in small print as "Document fingerprint (SHA-256)". The PDF of a cancelled or superseded notice comes back stamped CANCELLED or REPLACED.

### 4.5 Actions on the detail page (staff with `DN_W`)

Each action returns the updated notice. Replace the page state with it.

- **Issue** (`ISSUE`): `POST /api/demand-notices/{id}/issue`. First ask for confirmation: "Issue this notice? It will be numbered, the payer will be notified, and it can no longer be edited. Corrections will need a revision."
- **Record service** (`RECORD_SERVICE`): `POST /api/demand-notices/{id}/service`.
  - Body: `{ method, servedAt, servedTo, servedBy?, proof? }`.
  - `method` is one of `PERSONAL`, `SUBSTITUTED` (left with an adult at the address), `AFFIXED` (affixed at the premises), `REGISTERED_POST`, `COURIER`, `EMAIL`.
  - `servedAt` is a date-time: not in the future and not before issue.
  - `servedTo` is who received it and in what capacity ("Chika Eze, manager").
  - `servedBy` defaults to the signed-in officer.
  - `proof` (tracking number, waybill, photo or acknowledgement reference) is **required for every method except PERSONAL and EMAIL**.
  - EMAIL needs the payer to have an email on the notice.
  - Explain under the form: "The payment and objection periods start on the date of service."
  - After saving, show the due date and objection deadline the server returned.
- **Revise** (`REVISE`): `POST /api/demand-notices/{id}/revisions` with body `{ reason /* 10–500 */, lines? }`.
  - Leaving out `lines` copies the current liabilities.
  - It returns the **new draft** (status `DRAFT`, `revisionOf` set). Navigate to it and open the editor.
  - Explain: "The current notice stays in force until the revision is approved and issued. What the payer has paid carries over."
  - A revision cannot total less than what was already paid (400).
- **Request waiver, concession or cancellation** (`REQUEST_WAIVER`, `REQUEST_CONCESSION`, `REQUEST_CANCELLATION`): `POST /api/demand-notices/{id}/adjustments`.
  - Body: `{ type: 'WAIVER' | 'CONCESSION' | 'CANCELLATION', amount?, lineNo?, reason /* 10–500 */, legalBasis? }`.
  - **Waiver:** relief from penalty and interest only. The limit is the unpaid penalty and interest, per line (`penalty + interest - waived`, at most the line balance) or in total.
  - **Concession:** any reduction, up to the balance.
  - Both need `amount` and `legalBasis` (the law or approval that allows it).
  - `lineNo` is optional; leaving it out spreads the amount over the lines in order.
  - **Cancellation:** no amount or line. Only possible while nothing has been paid; otherwise the server says to use a concession.
  - Only one request can be pending per notice.
  - Show the limit next to the amount field, and the server's 409 message if it is exceeded.
- **Withdraw a pending request** (own or any, for `DN_W`): `POST /api/demand-notices/{id}/adjustments/{adjustmentId}/withdraw`.
- **Record a written objection** (`RECORD_OBJECTION`): `POST /api/demand-notices/{id}/objections`.
  - Body: `{ grounds /* 20–2000 */, receivedOn? /* YYYY-MM-DD, the day the letter reached the office; default today */ }`.
  - It is refused (409) if received after the objection deadline.
- **Send reminder** (`SEND_REMINDER`) and **Send final notice** (`SEND_FINAL_NOTICE`): `POST /api/demand-notices/{id}/enforcement`.
  - Body: `{ stage: 'REMINDER' | 'FINAL_NOTICE', details? }`.
  - The final notice can be sent once and gives the payer a set number of days; show the returned `finalNoticeDeadline`.
  - Both are emailed to the payer.

**When enforcement is not possible**, `actions` won't contain these buttons. If a staff member asks why, show `enforceableFrom`, plus the server's 409 message from a disabled-button tooltip if you call it. The 409 messages are:
- "Record service of the notice first…"
- "The payment and objection periods have not ended. Enforcement steps are possible from 2026-05-03"
- "The payer's objection must be decided…"
- "A waiver, concession or cancellation is waiting for a decision"
- "A revision of this notice is in progress"

### 4.6 Decisions (super admins and global admins)

On the detail page and in the Approvals area:
- **Approve notice** (`APPROVE`): `POST /api/demand-notices/{id}/approve`, body `{ note? }`.
- **Reject notice** (`REJECT`): `POST /api/demand-notices/{id}/reject`, body `{ note }` (10–500 characters, required).
- **Approve request:** `POST /api/demand-notices/{id}/adjustments/{adjustmentId}/approve`, body `{ note? }`.
- **Reject request:** `POST /api/demand-notices/{id}/adjustments/{adjustmentId}/reject`, body `{ note }` (10–500 characters).
  - The server re-checks the limits at approval time, because payments may have arrived (409 with the new limit).
  - Approving a cancellation closes the notice as `CANCELLED`.
- **Decide objection:** `POST /api/demand-notices/{id}/objections/{objectionId}/decision`, body `{ decision: 'UPHELD' | 'DISMISSED', note /* reasons, 10–1000, required */ }`.
  - Explain the choices in the dialog:
    - "Upheld: the notice will not be enforced; revise or cancel it."
    - "Dismissed: the amount remains due and enforcement may continue after the periods."
  - The payer is emailed the decision and reasons.
- **Authorise enforcement** (`AUTHORISE_ENFORCEMENT`): `POST /api/demand-notices/{id}/enforcement/authorise`, body `{ details /* 10–1000, what is authorised */ }`.
  - It is only offered after the final notice deadline has passed.
  - Ask for confirmation.

In each approval list, show who prepared or requested each item, and disable Approve and Reject on the signed-in user's own items, with the tooltip "Another super admin must decide". The server refuses them anyway with 403.

Pending queues:
- `GET /api/demand-notices/adjustments/pending?page=&size=` returns `{ id, noticeId, noticeNumber, payerName, type, status, amount, lineNo, reason, legalBasis, requestedBy, requestedAt, … }`.
- `GET /api/demand-notices/objections/pending?page=&size=` returns `{ id, noticeId, noticeNumber, payerName, status, grounds, receivedOn, filedByPayer, … }`.

Both are oldest first. Clicking a row opens the notice.

### 4.7 Payments

Payments are applied by the server when Paystack confirms them. They are applied to the liabilities in line order. Anything paid beyond the balance shows as `excess` ("refund due"). Payments made against a superseded notice number go to the revision that replaced it.

### 4.8 Statuses after actions

After any action, re-render from the response. Don't predict the status: for example, issuing a revision that carries over a full payment goes straight to `SETTLED`.

### 4.9 History: `GET /api/demand-notices/{id}/history`

The response is `{ action, fromStatus, toStatus, details, by, at }[]`, newest first. Show it as an audit timeline with human labels, for example `CREATED` → "Created", `OBJECTION_FILED` → "Objection filed", `ENFORCEMENT_AUTHORISED` → "Enforcement authorised". This is the legal record; never hide entries.

## 5. My Demand Notices (payers)

- **List:** `GET /api/demand-notices/mine?page=&size=`. Same row shape as §4.2. Only issued notices appear.
- **Detail:** `GET /api/demand-notices/mine/{noticeNumber}`. Same shape as §4.4, but internal fields (`notes`, `createdBy`, `documentSha256`, staff names on requests, proof of service) are null, and only approved waivers and concessions are listed. `actions` may contain `PAY` and `OBJECT`.
- Show:
  - the amount outstanding prominently;
  - the due date, with "Pay by {dueDate}" once served, and "The payment period starts when the notice is served on you" before that;
  - the objection deadline;
  - the liabilities with their legal basis;
  - payments.
- **Download PDF:** `GET /api/demand-notices/mine/{noticeNumber}/document`.
- **Pay** (`PAY`): `POST /api/demand-notices/mine/{noticeNumber}/payments`.
  - Body: `{ amount?, callbackUrl? }`. Leaving out `amount` pays the whole balance; a part payment can't exceed the balance (400).
  - It returns the same payment object as application payments: `{ reference, trackingReference, serviceType: 'DEMAND_NOTICE', amount, status, authorizationUrl, … }`.
  - Redirect to `authorizationUrl` with the existing Paystack flow, passing the same `callbackUrl` page you already use.
  - On return, the existing callback page verifies `reference` (`GET /api/payment/verify/{reference}`) as it does now. Send the payer back to the notice afterwards. Make the callback page route `serviceType === 'DEMAND_NOTICE'` back to `/my-demand-notices/{trackingReference}` instead of the application page.
  - Add an **"I have paid"** button that calls `POST /api/demand-notices/mine/{noticeNumber}/payments/confirm` and then reloads the notice.
  - If the status is `SUPERSEDED`, show "This notice has been replaced by {supersededBy.noticeNumber}" with a link instead of the Pay button.
- **Object** (`OBJECT`): `POST /api/demand-notices/mine/{noticeNumber}/objections`, body `{ grounds }` (20–2000 characters).
  - Explain: "State why you dispute this notice. While your objection is being considered, no enforcement will be taken. You will be emailed the decision."
  - Returns 409 after the deadline ("The period for objecting to this notice ended on …") or if one is already pending.
  - Show the payer's objections and their decisions and reasons on the notice.
- Payers are emailed when a notice is issued, reduced, cancelled or escalated, and when their objection is decided. Link the email's "View on the Portal" button target (`portalUrl`) to My Demand Notices if the portal supports deep links.

## 6. Other changes

- **Application fee screens:** if any screen lists `ServiceType` values from a hardcoded list, `DEMAND_NOTICE` is not an application and has no fee. `GET /api/payment/fees` already leaves it out.
- **My Payments and payment reports:** these may now include rows with `serviceType: 'DEMAND_NOTICE'` (label "Demand Notice"), where `trackingReference` is the notice number. Link those rows to the notice.

## 7. Check before you finish

- **As staff with `DN_W`:**
  - Create a CDN with two MDAs. Try a Standard notice with two MDAs (refused).
  - Submit the CDN.
  - Confirm there are no Approve or Reject buttons.
- **As a super admin who did not prepare it:** approve it. As the one who prepared one: Approve is disabled, and the server refuses with 403.
- **As staff:**
  - Issue it (numbered `CDN-<year>-000001`) and download the PDF.
  - Record service by registered post without proof (refused), then with proof. The due date and objection deadline appear.
- **As the payer:**
  - The notice is in My Demand Notices.
  - Pay part of it (status `PART_PAID`, payment listed).
  - Object (pending objection shown).
- **As staff:**
  - Reminder and final notice are not offered while the objection is pending or before `enforceableFrom`.
  - Request a waiver above the limit (409), then a valid one.
- **As a super admin:**
  - Approve the waiver (balance drops).
  - Dismiss the objection with reasons.
- **Revise an issued notice:** the revision is a draft linked to the original. After approval and issue, the original shows `SUPERSEDED` with a link, and the revision shows the carried-over payment.
- **As staff with only `DN_R`:** everything is read-only. **As a citizen:** the staff routes are blocked.
