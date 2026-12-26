# Prompt for the frontend: the application review page

Copy everything below the line into the assistant working on the portal repository.

---

Add an **application review page** for inspecting officers and admins. It shows everything an application contains: every submitted field, the uploaded documents (which open in the browser) and the history. Officers use it to review an application before they approve or reject it. Link to it from the staff inspection lists and from the Pending approvals page.

The backend is finished; do not change the API. First read the existing code and follow its conventions for API calls, auth, routing, guards, tables, tabs, file viewers, toasts and styling. Reuse the existing inspection list and status-change components; do not build a second set.

All requests need `Authorization: Bearer <token>`. JSON responses are wrapped as `{ status, message, data }`; errors are `{ status, message }`, so show `message`.

## Who sees it

Staff who can see everyone's applications: super admins, global admins and anyone with the `INSP_R` permission. That is the same rule as the inspection lists (`GET /inspection/pending-inspection`, `GET /inspection/paginated/inspection`), so use the same guard. Citizens get **403**: they never see the page or the links to it.

## The review

`GET /inspection/{id}/review`, where `id` is the inspection's `id` from the lists.

```ts
type ApplicationReview = {
  inspection: InspectionResponse;   // the same object the inspection lists return
  serviceLabel: string;             // "Business Registration", "Customary Land Allocation", ...
  applicant: { name: string | null; email: string | null; phone: string | null };
  sections: { title: string; fields: { label: string; value: string | null }[] }[];
  documents: {
    id: string;                     // used to open it, e.g. "passportPhoto"
    label: string;                  // "Passport photograph"
    fileName: string | null;
    contentType: string | null;     // "application/pdf", "image/png", ...
    size: number | null;            // bytes
    available: boolean;             // false: not uploaded, or the file is missing
  }[];
  history: {
    status: string; stage: string; changedBy: string; comment: string | null;
    changedAt: string;              // ISO date-time, e.g. "2026-12-20T10:00:00"
  }[];
};
```

Errors: **404** "Application not found" (show a not-found state with a link back to the list); **403** (see above).

## The page

Route it as `/staff/applications/{id}/review`, or whatever matches the portal's staff routes. Lay it out as follows:

1. **Header**: `serviceLabel`, the tracking reference (`inspection.trackingReference`, copyable), the status badge, the payment status, and "In this stage since …" from `inspection.stageEnteredAt` when it is not null. If `inspection.overridden` is true, show the same **Overridden** badge and reason as the inspection lists.
2. **Applicant**: name, email (as a `mailto:` link) and phone (as a `tel:` link). Show "Not provided" for any that are null.
3. **What they are applying for**: `inspection.description`, as plain text with line breaks kept, or "Not provided" when null. Put it near the top, because officers read it first.
4. **Application details**: one card or accordion per entry in `sections`, in the order given, titled with `title`. Show each field as a label and value pair in two columns on wide screens and one on narrow ones. Show a null `value` as a muted "Not provided". Values are already formatted text (dates as `yyyy-MM-dd`, Yes/No, names rather than ids): display them as they are, never as HTML. If `sections` is empty, show "The details of this application are not available here."
5. **Documents**: a list with each document's `label`, and when `available` is true its `fileName`, type and size (in KB or MB) with a **View** button. When `available` is false, show "Not uploaded" in muted text and no button. If `documents` is empty, show "This application has no documents."
6. **History**: a timeline, oldest first, of `status`, `stage`, `changedBy`, `comment` and `changedAt`. Map stages to readable labels if the portal already does so (for example `PAYMENT_CONFIRMED` is "Payment confirmed", and `OVERRIDE_APPROVED` and `OVERRIDE_REJECTED` are "Approved by override" and "Rejected by override"). Show "No history yet" when it is empty.
7. **Actions**: the existing status-change controls (`PUT /inspection/{id}/status`), unchanged, with the same permission rules. Put them at the bottom or in a sticky footer, so the officer reads the application first. For global admins on a pending application, also show the **Override** action from the Pending approvals page, reusing that dialog. After any action, reload the review.

## Opening a document

`GET /inspection/{id}/documents/{documentId}`, where `documentId` is a document's `id`.

The response is the file itself (not JSON), with its content type and `Content-Disposition: inline`. Because it needs the bearer token, do not put the URL in an `<a href>` or `<img src>`. Fetch it with the token as a blob, then:
- **PDF** (`application/pdf`): show it in a viewer dialog (an `<iframe>` or `<object>` on an object URL), with **Download** and **Open in new tab** buttons.
- **Images** (`image/*`): show them in the same dialog, scaled to fit.
- **Anything else**: download it with `fileName` as the name.

Revoke the object URL when the dialog closes. Show a loading state while fetching.

Errors arrive as JSON `{ status, message }` (read the body as text and parse it when the response is not OK). Show `message` in a toast and keep the page as it is:
- **404** "This document was not uploaded".
- **404** "The file for this document is missing": also mark that document as unavailable on the page.
- **404** "Application not found".
- **403**: see "Who sees it".

## Links to the page

- In the staff inspection lists (`GET /inspection/pending-inspection` and the paginated ones), add a **Review** action on each row, or make the row open the review.
- On the Pending approvals page (global admins), add the same **Review** action next to **Override**.
- Do not add links to the review on the citizen side.

## What does not change

Every existing endpoint and field is unchanged, including the inspection lists, `PUT /inspection/{id}/status` and the citizen's own `GET /api/tracking/{trackingReference}`. The Certificate of Occupancy, ground rent and statutory allocation upload lists do not have this review, because those applications have no inspection. They have their own review page, described in `docs/frontend-land-upload-review-prompt.md`.

## Check before you finish

- Only staff who can see everyone's applications can reach the page; citizens never see links to it.
- Every section and field appears in the order given, and null values show "Not provided".
- Documents open in the viewer with the token, and unavailable ones have no View button.
- A missing file shows the message and is then marked unavailable.
- The history is oldest first, and after a status change or override the page reloads.
- No value is rendered as HTML.
