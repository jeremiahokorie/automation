# Prompt for the frontend: permit download and reports

Copy everything below the line into the assistant working on the portal repository. Apply it after `frontend-payment-prompt.md`.

---

Add permit download and a Reports page to our portal, for both citizens and admins. The backend is finished; do not change the API. First read the existing code and follow its conventions for API calls, auth, routing, state, tables, forms and styling. Reuse existing components.

All requests need `Authorization: Bearer <token>`, so a plain link or `window.open(apiUrl)` **will not work** for downloads. Fetch files as blobs.

## 1. Shared file helper

Create one helper and use it for every permit and report:

- Fetch with the auth header and read the response as a blob.
- If the status is not 2xx, the body is JSON even though you expected a file. Read it with `JSON.parse(await blob.text())` and show its `message`.
- `openFile`: open the blob in a new tab for viewing and printing. Open the tab synchronously in the click handler, before awaiting the request, or the browser will block it; close the tab if the request fails.
- `downloadFile`: save the blob using `<a download>`. Take the file name from the `Content-Disposition` response header.
- Revoke object URLs after a delay, not immediately.

## 2. Permit on the citizen portal

`GET /api/tracking/my-applications` and `GET /api/tracking/{trackingReference}` return `permitAvailable`. It becomes `true` once a super admin approves. This works for every application type, including applications approved before online payment existed.

- When `permitAvailable` is true, show **View / print** and **Download** in the applications list and on the detail page. Both use `GET /api/tracking/{trackingReference}/permit` (PDF). Save it as `<trackingReference>.pdf`.
- Otherwise show the current stage instead of a disabled button: `UNPAID` → "Pay to continue", `PENDING` or `IN_REVIEW` → "Under review", `REJECTED` → "Rejected" with the last history comment.
- Refetch when the page regains focus, so an approval appears without signing in again.
- Remove any use of `permitUrl`, `GET /business/{businessNumber}/permit` and `GET /api/environment/{id}/permit` for citizens. Use the tracking endpoint for all types.

## 3. Reports page

One page, used by everyone. **The server decides whose records are included**: super admins and anyone with the `REPORT_GEN` permission (staff and admins by default) get everyone's; citizens get only their own. Do not filter by user in the browser.

- Citizens: menu item "My reports" at `/reports`, with the Applications and Payments reports only.
- Admins: menu item "Reports" in the admin area, with every source below.

| `source` | Title | `status` values | Who |
|---|---|---|---|
| `APPLICATIONS` | Applications | `PENDING`, `IN_REVIEW`, `APPROVED`, `REJECTED`, `CANCELLED`, `ACTION_REQUIRED` | all |
| `PAYMENTS` | Payments | `PENDING`, `SUCCESS`, `FAILED` | all |
| `COMMERCE` | Business registrations | `PENDING`, `UNDER_REVIEW`, `REVIEWED`, `VERIFIED`, `APPROVED`, `REJECTED`, `CANCELLED` | admin menu |
| `BASEPA` | Environmental permits | same as `COMMERCE` | admin menu |
| `WARD_ACTIVITY` | Ward activities | `COMPLETED`, `ONGOING`, `NEEDS_ATTENTION` | admin only (403 for others) |

### Filters (query parameters, all optional except `source`)

- `source`
- `startDate`, `endDate`: `YYYY-MM-DD`, both inclusive
- `status`: from the table above; reset it when the source changes
- `serviceType`: `APPLICATIONS` and `PAYMENTS` only. Get the options from `GET /api/payment/fees` (`serviceType` and `name`)
- `paymentStatus`: `APPLICATIONS` only, `UNPAID` or `PAID`
- `userId`: admins only, to report on one applicant

Leave out empty filters; do not send empty strings.

### Spool the report on screen

`GET /api/reporting/preview?source=...&page=0&size=20` (maximum size 100) returns `{ status, message, data }`:

```ts
type ReportPreview = {
  title: string;
  columns: string[];
  rows: (string | number | null)[][];  // values in the same order as columns
  totals: Record<string, number>;      // e.g. { "Total received (NGN)": 204000.5 }; may be empty
  page: number;                        // starts at 0
  size: number;
  totalElements: number;
  totalPages: number;
};
```

- Build the table from `columns` and `rows`. Do not hardcode columns.
- Format ISO date-times for reading, right-align numbers, format columns ending in "(NGN)" as money, show statuses as the app's existing badges, and show null as "—".
- Show each entry in `totals` as a summary card above the table. Totals cover the whole report, not just this page.
- Load the report when the user clicks **Generate report**, not on every filter change. Keep the filters in the URL so a report can be refreshed or shared.
- Include loading, empty ("No records match these filters") and error states.

### Download

`GET /api/reporting/download` with the same filters plus `format`:

- **Download PDF**: `format=PDF`
- **Download Excel**: `format=EXCEL` (an `.xlsx` file)
- **CSV**: `format=CSV`, admins only, as a secondary option
- **Print**: open the PDF with `openFile`

Downloads contain every matching record, not just the page on screen. Use the filters from the last generated report, so the file matches what is displayed. Disable the buttons and show progress while a file is being prepared, and disable them when there are no records.

`GET /api/reporting/spool` is the old endpoint that returns a base64 file. It now requires a login and limits citizens to their own records. Move any screen that uses it to the two endpoints above.

## Errors

Show the response's `message`.

| Status | Meaning |
|---|---|
| 400 | Invalid filter, such as a start date after the end date |
| 401 / 403 | Not signed in, or not allowed to see this report |
| 404 | No permit yet, or the application belongs to someone else |
| 422 | More than 10,000 records; ask the user to choose a shorter date range |

## Check before finishing

Confirm that: a citizen sees only their own applications and payments; an admin sees everyone's; the PDF and Excel files open and match the on-screen filters; an application without approval offers no permit; after a super admin approves, the citizen can view, print and download it; another citizen cannot open it; and a failed download shows the server's message instead of saving a broken file. Add tests in line with the project's existing ones, then list the files you changed and anything in the API that did not match this description.
