# Prompt for the frontend: description and declaration on every application form

Copy everything below the line into the assistant working on the portal repository.

---

Add two things to **every application form** in the portal:

1. A required **Description** field, where applicants explain what they are applying for and why.
2. A required **confirmation checkbox**, which they must tick before submitting. It confirms a declaration and indemnity whose full text is **hidden by default**: the applicant can expand it to read it.

The backend is finished; do not change the API. Build this as **one shared component** (for example `<ApplicationDeclaration>`) used by every form, not as a copy in each. First read the existing code and follow its conventions for API calls, auth, forms, validation messages, collapsible sections and styling.

All requests need `Authorization: Bearer <token>`.

## The forms

Every form below now **requires** both fields; the backend refuses a submission without them.

| Form | Endpoint | Body |
|---|---|---|
| Business registration | `POST /business/register` | JSON |
| Business renewal | `POST /business/renewals` | JSON |
| Environmental permit | `POST /api/environment/apply` | JSON |
| Environmental permit renewal | `PUT /api/environment/renew` | JSON |
| School registration | `POST /api/education/register-school` | JSON |
| Lesson centre registration | `POST /api/education/register-lesson-centre` | JSON |
| Health facility registration | `POST /api/health/register-facility` | JSON |
| Research ethical approval | `POST /api/health/register-research` | JSON |
| Abia State ID | `POST /abia-id/apply` | JSON |
| Customary land (with files) | `POST /api/land/submit-customary` | multipart: JSON part `data` |
| Customary land (data only) | `POST /api/land/submit-customary-data` | JSON |
| Certificate of Occupancy | `POST /api/lands/certificate-of-occupancy/upload` | multipart form fields |
| Ground rent | `POST /api/lands/ground-rent/upload` | multipart form fields |
| Statutory allocation upload | `POST /api/lands/statutory-allocation/upload` | multipart form fields |

If the portal has a form for an endpoint not in this list, leave it alone and say so in your summary.

Add two fields to each request; everything else stays as it is:

```ts
description: string;          // required, 20 to 2000 characters (trimmed)
declarationAccepted: boolean; // required, must be true
```

- **JSON bodies**: add them to the body. For `submit-customary`, add them to the JSON `data` part.
- **Multipart form fields** (Certificate of Occupancy, ground rent, statutory allocation upload): send them as two more form fields, `description` and `declarationAccepted` (`"true"`), next to `applicantName` or `baNo`.

## The declaration text

Load it once from `GET /api/declaration` and cache it for the session. Do not hard-code it: the wording may change.

```ts
{
  status: number;
  message: string;
  data: {
    version: string;              // "1"
    title: string;                // "Declaration and indemnity"
    confirmationLabel: string;    // the checkbox label
    text: string;                 // paragraphs separated by a blank line
    minDescriptionLength: number; // 20
    maxDescriptionLength: number; // 2000
  }
}
```

If the request fails, show an error in place of the checkbox, with a retry, and keep the submit button disabled. Never let anyone submit without the checkbox.

## The shared component

Place it **at the end of each form, just above the submit button**, in this order:

1. **Description**: a multi-line text area (about 4 rows), labelled "Description of what you are applying for", with the helper text "Explain what you are applying for and what you want to achieve." Show a character counter (`123 / 2000`). Use `maxDescriptionLength` as the input's max length.
2. **Confirmation checkbox**: unticked by default, labelled with `confirmationLabel`.
3. **The declaration, hidden**: directly under the checkbox, a link-style toggle "Read the declaration and indemnity", collapsed by default. Expanding it shows `title` and `text` (split `text` on blank lines into paragraphs) in a bordered, scrollable box of limited height. Use `aria-expanded` and `aria-controls` on the toggle. Ticking the checkbox does not need the text to be open, and does not open it.

Validate before submitting, and show the messages under the fields:
- Description empty or only spaces: "Describe what you are applying for"
- Description shorter than `minDescriptionLength` after trimming: "Describe what you are applying for in at least 20 characters"
- Checkbox not ticked: "Confirm the declaration and indemnity before you submit"

Send the description trimmed. Keep the submit button enabled, so pressing it shows these messages, unless the portal's forms disable submit until they are valid; in that case, do the same.

On forms with several steps, put the component on the last step (the review or submit step), not on every step.

## Errors from the backend

The backend checks the same rules and answers **400** with `{ status, message }`. The messages are:
- "Describe what you are applying for"
- "Describe what you are applying for in at least 20 characters"
- "The description must be 2000 characters or fewer"
- "Confirm the declaration and indemnity before you submit"

Show `message` next to the component, or as a toast. Keep everything the applicant typed, including the description and the ticked checkbox.

## Showing the description

The description is saved with each submission. A renewal has its own description, so ask for a new one on the renewal forms. Do not pre-fill it from the original application.

These responses gain an optional `description: string | null` field (added only; nothing is renamed). It is `null` on applications made before this change: show "Not provided" there.

| Response | Endpoint | Where to show it |
|---|---|---|
| Applicant's application list | `GET /api/tracking/my-applications` | optional: one line, truncated, in each row or card |
| Applicant's application details | `GET /api/tracking/{trackingReference}` | a "Description" section near the top |
| Officer's inspection queue | `GET /inspection/pending-inspection`, `GET /inspection/paginated/...` | in the row details or review panel, so officers read it before deciding. This is the description from the current submission. |
| Certificate of Occupancy list | `GET /api/lands/certificate-of-occupancy/all` | a column or detail field |
| Ground rent list | `GET /api/lands/ground-rent/all` | a column or detail field |
| Statutory allocation list | `GET /api/lands/statutory-allocation/all` | a column or detail field |

Show it as plain text with line breaks kept. Never render it as HTML.

## Check before you finish

- Every form in the table shows the description and the checkbox, and none can be submitted without them.
- The declaration text is collapsed when the form opens and expands and collapses with the toggle.
- A 400 from the backend shows its message and keeps what was typed.
- Multipart forms send `description` and `declarationAccepted` as form fields; `submit-customary` sends them inside `data`.
- Old applications without a description show "Not provided".
