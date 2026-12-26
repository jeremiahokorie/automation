# Frontend prompt: permit signatories (global admin settings)

Add a **Signatories** page to the global admin settings, next to Branding and Payment. On it, global admins set, for each authority that signs permits and licences, the title and name printed in the signature block and upload the signature image. Every permit and licence generated after a change shows it. Permits already generated keep what they were generated with.

Follow the existing settings pages (Branding in particular) for layout, the image upload control, toasts and error display. Don't change any other screen.

## Who sees it

Only global admins (`roles` contains `GLOBALADMIN`). Hide the menu entry from everyone else, super admins included. Every endpoint below answers 403 `"Only a global admin can manage system settings"` to anyone else; show that message if it ever happens.

## API

JSON responses are wrapped as `{ status, message, data }`; errors are `{ status, message }`. Show `message` as it is.

```ts
type SignatoryKey = "COMMERCE" | "ENVIRONMENT" | "EDUCATION" | "HEALTH" | "LANDS" | "TRANSPORTATION";

type Signatory = {
  key: SignatoryKey;
  ministry: string;            // "Ministry of Health"
  title: string;               // printed under the signature
  name: string | null;         // printed in bold above the title when set
  signatureUrl: string | null; // "/api/settings/signatories/HEALTH/signature?v=3"; null when none
  documents: string[];         // what this authority signs
  updatedAt: string | null;    // ISO date-time; null if never changed
  updatedBy: string | null;    // email of the global admin who last changed it
};
```

| Call | Body | Returns |
|---|---|---|
| `GET /api/settings/signatories` | | `Signatory[]`, in display order |
| `PUT /api/settings/signatories/{key}` | `{ "title": string, "name": string }` | the updated `Signatory` |
| `POST /api/settings/signatories/{key}/signature` | `multipart/form-data`, one part `file` | the updated `Signatory` |
| `DELETE /api/settings/signatories/{key}/signature` | | the updated `Signatory`, `signatureUrl: null` |
| `GET /api/settings/signatories/{key}/signature` | | the image bytes (`Cache-Control: no-store`) |
| `GET /api/settings/signatories/{key}/sample` | | a sample permit PDF stamped SAMPLE, `inline; filename="sample-permit.pdf"` |

Errors:

| Status | Message | When |
|---|---|---|
| 400 | Enter the title printed under the signature | title empty after trimming |
| 400 | The title must be 120 characters or fewer | |
| 400 | The name must be 120 characters or fewer | |
| 400 | Choose a PNG or JPG image of the signature. | any other file type (checked by content, not name) |
| 400 | The signature must be 512 KB or smaller. | |
| 400 | The signature image could not be read. | corrupt image |
| 400 | The signature image must be 4000 by 4000 pixels or smaller. | |
| 404 | Signatory not found | unknown key |
| 404 | No signature has been uploaded | image requested when there is none |

## Loading the image and the sample: never as a plain URL

The signature and the sample need the JWT, so `<img src={signatureUrl}>` and `<a href>` will not work. Fetch them with the authorised API client as a blob, show them through `URL.createObjectURL`, and revoke the object URL when the component unmounts or the image changes. Prefix `signatureUrl` with the API base URL. The `v` in it changes on every upload, so use the URL as the cache key: refetch when it changes, and show nothing (no request) when it is null.

Never save the image or the object URL in local storage, and don't log them.

## The page

A heading "Signatories" and one line: "The signature, name and title printed on permits and licences. Changes apply to permits generated from now on; permits already issued keep their signature."

Then one card per signatory, in the order returned:

- **Header:** `ministry`, and under it "Signs: " + `documents` joined with ", ".
- **Signature:** a preview box about 300 × 80 px with the image fitted (`object-fit: contain`) on a white background, or "No signature uploaded" in muted text. Buttons: **Upload signature** (or **Replace signature** when there is one) and **Remove** (only when there is one).
  - Accept `image/png,image/jpeg`. Before sending, check in the browser that the file is PNG or JPEG and at most 512 KB, with the same messages as the server; the server checks again.
  - While uploading, disable the card's buttons and show progress. On success, update the card from the response and toast "Signature uploaded".
  - **Remove** asks first: "Remove the signature for {ministry}? Permits generated from now on will print no signature." On success, toast "Signature removed".
  - Suggest under the box: "Use a PNG with a transparent or white background, wider than tall, about 600 × 160 pixels."
- **Text:** two fields with a live character count `n/120`:
  - **Title printed under the signature** (required), e.g. "Honourable Commissioner for Health".
  - **Name** (optional), e.g. "Dr. Ngozi Okafor". Help text: "Leave empty to print the title only."
  - **Save** is enabled only when a value changed and the title is not empty. Trim both before sending; send `name: ""` to clear it. On success, update the card from the response and toast "Signatory saved". On 400, show the message under the field it concerns and keep what was typed.
- **Preview permit:** opens the sample PDF in a new tab (fetched as a blob, as above). Note next to it: "Shows the saved signatory; save your changes first."
- **Footer:** "Last changed {updatedAt, local date and time} by {updatedBy}", or "Not changed yet" when `updatedAt` is null.

A pending text change in one card must not be lost by uploading or removing the signature in the same card: update only the signature part of the card from that response.

On load failure, show the error with a **Retry** button. While loading, show skeleton cards.

## Labels

| key | Label |
|---|---|
| COMMERCE | Ministry of Commerce |
| ENVIRONMENT | Ministry of Environment |
| EDUCATION | Ministry of Education |
| HEALTH | Ministry of Health |
| LANDS | Ministry of Lands |
| TRANSPORTATION | Ministry of Transportation |

Use `ministry` from the response; the table is only for places with a key and no response.

## Checklist

- [ ] Menu entry and page visible to global admins only.
- [ ] Images and the sample are fetched with the token as blobs, object URLs revoked.
- [ ] Upload checks type and size first; every server message is shown as it is.
- [ ] Save sends trimmed values; a blank name clears it; field errors keep the input.
- [ ] Remove asks first.
- [ ] The preview opens the sample PDF in a new tab.
- [ ] "Last changed" shows the local time and the email.
