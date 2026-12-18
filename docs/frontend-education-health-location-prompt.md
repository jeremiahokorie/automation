# Prompt for the frontend: location (local government and ward) on education and health forms

Copy everything below the line into the assistant working on the portal repository.

---

Add a **Location** section, with a local government area and a ward, to the four education and health application forms. Show the location wherever these applications are listed or viewed. The backend is finished; do not change the API. The business registration form already has the same two dropdowns: find that component and reuse it (or extract it into a shared component) rather than building a second one. First read the existing code and follow its conventions for API calls, auth, forms, validation messages, dropdowns, tables and styling.

All requests need `Authorization: Bearer <token>`.

## The forms

| Form | Endpoint | Location |
|---|---|---|
| School registration | `POST /api/education/register-school` | **required** |
| Lesson centre registration | `POST /api/education/register-lesson-centre` | **required** |
| Health facility registration | `POST /api/health/register-facility` | **required** |
| Research ethical approval | `POST /api/health/register-research` | optional, labelled "Where the research takes place (optional)" |

Add two fields to each request body; everything else stays as it is:

```ts
localGovernmentId: string;  // id from GET /local-governments
wardId: string;             // id from GET /wards/local-governments/{localGovernmentId}/wards
```

For the research form, send both or neither. If an LGA is chosen, the ward is required.

## The Location section

Place it after the address field, under a "Location" heading:

1. **Local government area** dropdown: `GET /local-governments`. Each item is `{ id, name, headquarters, wardCount }`. Sort by name.
2. **Ward** dropdown: `GET /wards/local-governments/{localGovernmentId}/wards`, loaded when an LGA is chosen. Each item is `{ id, name, localGovernmentId, localGovernmentName }`. Keep it disabled until an LGA is chosen. Clear the chosen ward whenever the LGA changes, and show a loading state while wards load.
3. Make both searchable if the portal's dropdown supports it (there are many wards).
4. Validate before submitting, with these messages shown under the fields:
   - School: "Select the local government area of the school" / "Select the ward of the school"
   - Lesson centre: "… of the lesson centre"
   - Health facility: "… of the facility"
   - Research (only when an LGA is chosen): "Select the ward of the research site"

The backend checks the same rules and answers **400** with `{ status, message }`. Show `message` next to the Location section or as a toast. The possible messages are the ones above, plus:
- "The selected local government area does not exist"
- "The selected ward does not exist"
- "The selected ward is not in <LGA name>"

Keep the rest of the form filled in when this happens.

## Showing the location

The responses gain four fields (only added; nothing renamed):

```ts
localGovernmentId: string | null;
localGovernmentName: string | null;
wardId: string | null;
wardName: string | null;
```

They are on:
- the response to each submission above, alongside the existing `payment`
- `GET /api/education/schools` and `GET /api/education/lesson-centres` (items in `content`)
- `GET /api/health/facilities` and `GET /api/health/research` (items in `content`)

These education and health endpoints return the object or page **directly**, not wrapped in `{ status, data }`. Keep reading them the way the portal already does.

- Applicant lists and details: show "Ward, LGA", e.g. "Ariaria Market, Aba North". Put it under the address, or in a "Location" column if the table has room.
- Staff and officer lists and the review screens: add a "Location" column or field.
- Applications made before this change, and research submitted without a location, have `null` for all four. Show "—", or leave the field out. Never show "null" or "undefined".
- If a submission summary or confirmation page lists what was entered, include the LGA and ward names.

The issued licence PDFs now print "Ward:" and "Local Government Area:" when they were recorded. Nothing to do in the frontend for that.

## Do not change

- Any other field, endpoint, or the payment step after submission.
- The business registration form's behaviour (only reuse its dropdowns).

## Check before finishing

- Each of the three required forms can't be submitted without an LGA and ward, and shows the field messages.
- Choosing an LGA loads only its wards. Changing the LGA clears the ward.
- A school, lesson centre and health facility submit successfully and go on to payment as before. Their lists show the location.
- The research form submits without a location. With only an LGA it asks for the ward. With both it shows the location in the list.
- Older applications without a location display cleanly in every list and detail view.
- No new console errors.
