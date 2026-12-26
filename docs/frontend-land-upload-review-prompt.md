# Prompt for the frontend: the land upload review page

Copy everything below the line into the assistant working on the portal repository.

---

Add a **review page for the three land uploads**: Certificate of Occupancy, ground rent and the statutory allocation upload. It shows everything an upload contains: its submitted fields, the applicant's description and declaration, and its documents, which open in the browser. Staff use it before they approve or reject an upload. Link to it from the staff lists of the three uploads.

These uploads have no inspection or tracking record. They are not on the application review page (`/inspection/{id}/review`) and never will be, so this is a separate page with its own endpoints. It looks the same as the application review page, so reuse that page's components: the applicant card, the section cards, the document list and the document viewer dialog. Do not build a second set.

The backend is finished; do not change the API. First read the existing code and follow its conventions for API calls, auth, routing, guards, toasts and styling.

All requests need `Authorization: Bearer <token>`. JSON responses are wrapped as `{ status, message, data }`; errors are `{ status, message }`, so show `message`.

## Who sees it

Staff only. Each type needs **both** `INSP_R` and that type's read permission:

| Upload | `type` path segment | Read permission |
|---|---|---|
| Certificate of Occupancy | `certificate-of-occupancy` | `COO_R` |
| Ground rent | `ground-rent` | `GR_R` |
| Statutory allocation upload | `statutory-allocation` | `STAT_ALLOC_R` |

Super admins and global admins can see all three. Citizens also hold `COO_R`, `GR_R` and `STAT_ALLOC_R`, so the read permission alone is **not** enough: guard on `INSP_R` as well (or super admin). Anyone else gets **403**, and must never see the page or links to it.

## The review

`GET /api/lands/{type}/{id}/review`, where `id` is the upload's `id` from its list (`GET /api/lands/{type}/all`).

```ts
type LandUploadReview = {
  id: number;
  type: "CERTIFICATE_OF_OCCUPANCY" | "GROUND_RENT" | "STATUTORY_ALLOCATION";
  serviceLabel: string;              // "Certificate of Occupancy", "Ground rent",
                                     // "Statutory land allocation (document upload)"
  status: string;                    // "PENDING", "APPROVED", "REJECTED", ...
  createdAt: string | null;          // ISO date-time
  comment: string | null;            // the decision comment, if decided
  approvalDate: string | null;       // "yyyy-MM-dd"
  rejectionDate: string | null;      // "yyyy-MM-dd"
  description: string | null;        // what they are applying for; null on older uploads
  declarationAcceptedAt: string | null;  // ISO date-time; null on older uploads
  declarationVersion: string | null;
  applicant: { name: string | null; email: string | null; phone: string | null };
  sections: { title: string; fields: { label: string; value: string | null }[] }[];
  documents: {
    id: string;                      // used to open it, e.g. "districtHeadLetter"
    label: string;
    fileName: string | null;
    contentType: string | null;
    size: number | null;             // bytes
    available: boolean;              // false: not uploaded, or the file is missing
  }[];
};
```

`applicant`, `sections` and `documents` have the same shapes as on the application review page.

What each type contains:
- **Certificate of Occupancy**: an "Applicant" section (name and email), a "Certificate" section ("Certificate issued": Yes or No), and 6 documents.
- **Ground rent**: a "Land" section (BA number, land number, record, rent) and 1 document, the optional supporting file. The ground rent form records no applicant, so every `applicant` field is null.
- **Statutory allocation upload**: an "Applicant" section (name and email) and 5 documents.

Render whatever `sections` and `documents` contain, in the order given; do not hard-code these lists.

Errors: **404** "Application not found" (show a not-found state with a link back to the list); **403** (see above).

## The page

Route it as `/staff/lands/{type}/{id}/review`, or whatever matches the portal's staff routes. Lay it out like the application review page:

1. **Header**: `serviceLabel`, the status badge, and "Submitted on …" from `createdAt`. When decided, show "Approved on …" or "Rejected on …" from `approvalDate` or `rejectionDate`, and the `comment`.
2. **Applicant**: name, email (as a `mailto:` link) and phone, with "Not provided" for any that are null. For ground rent, where all three are null, show "The ground rent form does not record an applicant" instead of three empty rows.
3. **What they are applying for**: `description`, as plain text with line breaks kept, near the top. Below it, "Declaration accepted on …" from `declarationAcceptedAt`. When both are null (uploads made before the declaration existed), show "Submitted before the declaration was required" in muted text.
4. **Details**: one card per entry in `sections`, as on the application review page. Show a null `value` as a muted "Not provided". Values are already formatted text: display them as they are, never as HTML.
5. **Documents**: the same document list as the application review page: label, file name, type and size, with a **View** button when `available` is true, or "Not uploaded" in muted text when it is false.
6. **Actions**: the existing approve and reject controls for that type, unchanged, with the same rules: approve (`PUT /api/lands/{type}/{id}/approve`) is super admin only, and reject (`PUT /api/lands/{type}/{id}/reject`, needs `COO_A`, `GR_A` or `STAT_ALLOC_A`) both take `{ comment }`. Show them only while the status is `PENDING`. Put them at the bottom, and reload the review after either. For an approved Certificate of Occupancy, keep the existing certificate download (`GET /api/lands/certificate-of-occupancy/{id}/download`).

There is no history timeline: these uploads have no tracking record. Do not show an empty one.

## Opening a document

`GET /api/lands/{type}/{id}/documents/{documentId}`, where `documentId` is a document's `id`.

It behaves exactly like `GET /inspection/{id}/documents/{documentId}`, so reuse the same viewer. The response is the file itself (not JSON), with `Content-Disposition: inline`. It needs the bearer token, so fetch it as a blob rather than putting the URL in an `<a href>` or `<img src>`. Show PDFs and images in the viewer dialog and download anything else. Revoke the object URL when the dialog closes.

Errors arrive as JSON `{ status, message }`. Show `message` in a toast and keep the page as it is:
- **404** "This document was not uploaded".
- **404** "The file for this document is missing": also mark that document as unavailable on the page.
- **404** "Application not found".
- **403**: see "Who sees it".

## Links to the page

- On the staff lists of the three uploads (`GET /api/lands/certificate-of-occupancy/all`, `GET /api/lands/ground-rent/all`, `GET /api/lands/statutory-allocation/all`), add a **Review** action on each row, shown only to users who pass the guard above.
- Where these lists show stored document paths or link to files directly, replace that with the review page: the stored paths are server paths and do not open in the browser.
- Do not add links to the review on the citizen side, even though citizens can open those lists.

## What does not change

Every existing endpoint and field is unchanged: the three upload forms, the three lists, approve, reject and the certificate download. The application review page and its endpoints are unchanged too.

## Check before you finish

- Only staff with `INSP_R` and the type's read permission (or super admins) reach the page; citizens never see links to it.
- Every section and field appears in the order given, and null values show "Not provided".
- Ground rent shows the "does not record an applicant" message, and older uploads show the "before the declaration" note.
- Documents open in the shared viewer with the token, and unavailable ones have no View button.
- A missing file shows the message and is then marked unavailable.
- Approve and reject appear only while pending and follow the existing permission rules, and the page reloads after either.
- No value is rendered as HTML.
