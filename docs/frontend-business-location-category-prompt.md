# Prompt for the frontend: business location and categories

Copy everything below the line into the assistant working on the portal repository.

---

Update business registration so the applicant picks where the business operates (local government area and ward) and what kind of business it is (category), and add an admin page for managing business categories. The backend is finished; do not change the API. First read the existing code and follow its conventions for API calls, auth, routing, forms, tables, dropdowns and styling. Reuse existing components, in particular any LGA and ward dropdowns already used elsewhere (for example on the Manage Users form).

All requests need `Authorization: Bearer <token>` unless marked public. Responses are wrapped as `{ status, message, data }`. Errors come back as `{ status, message }`: show `message` to the user.

## 1. Business registration form

`POST /business/register` now **requires** three more fields. Registrations without them are refused with 400, so this form must be updated before or together with the backend release.

```ts
{
  businessName: string; ownerName: string; businessNumber: string;   // businessNumber: at least 5 characters
  address: string; phone: string; email: string;
  comment?: string;
  localGovernmentId: string;   // new, required
  wardId: string;              // new, required, must be a ward in that LGA
  businessTypeId: number;      // new, required, the category id
}
```

Add a **Location** section to the form, beside the existing address field:

1. **Local government area** dropdown: `GET /local-governments` (public). Each item is `{ id, name, headquarters, wardCount }`. Sort by name.
2. **Ward** dropdown: `GET /wards/local-governments/{lgaId}/wards` (public), loaded when an LGA is chosen. Each item is `{ id, name, localGovernmentId, localGovernmentName }`.
   - Disable it until an LGA is chosen, and show a loading state while it loads.
   - Clear the chosen ward whenever the LGA changes.
   - If an LGA has no wards, say "No wards are listed for this LGA yet" and do not allow submitting.
3. **Address**: keep the existing field and label it "Street address".

Add a **Business category** dropdown: `GET /business/categories`. Each item is `{ id, name, description, active, businessCount }`. The list only contains active categories, sorted by name. Show `description` as helper text under the dropdown once a category is chosen. Make the dropdown searchable if the existing component library supports it.

Validation before submitting: all three are required, with the messages "Select the local government area", "Select the ward" and "Select a business category". The server checks the same rules and returns 400 with a message, for example "The selected ward is not in Aba South" or "The business category 'Mining' is no longer offered". Show that message next to the form. If the category is no longer offered, reload the categories.

Other errors that are now clearer:

- 400 "Business number must be at least 5 characters long".
- 409 "A business with this business number is already registered": show it on the business number field.

Keep the existing payment step after a successful registration; the response still includes `payment`.

## 2. Showing location and category

Every business response (`POST /business/register`, `GET /business/businesses`, `GET /business/paginated/businesses`, `GET /business/paginated/businesses/{offset}/{pageSize}`, `PUT /business/{businessNumber}/verify`) now also has:

```ts
localGovernmentId: string | null; localGovernmentName: string | null;
wardId: string | null;            wardName: string | null;
businessTypeId: number | null;    businessTypeName: string | null;
```

- **Business lists** (the citizen's own list and the staff list): add a Category column and a Location column showing "Ward, LGA".
- **Business details and verification screens**: show Category, LGA, Ward and Address.
- Businesses registered before this release have `null` for all six fields. Show "Not recorded", never "null" or an empty cell.
- If the lists have client-side filters, add filters for category and LGA, using the same dropdown data.

## 3. Admin page: Business categories

Show a "Business categories" page under the existing settings or configuration menu, only to users with the `SYS_CFG` permission or the `SUPERADMIN` role (use `can('SYS_CFG')` or the existing equivalent). The server returns 403 to everyone else.

- **List**: `GET /business/categories?includeInactive=true`. This returns every category, including inactive ones. Show a table with Name, Description, Status (Active or Inactive badge), Businesses (`businessCount`) and actions.
- **Create**: `POST /business/categories` with `{ name: string; description?: string; active?: boolean }` returns 201.
  - The name is required, at most 100 characters. The description is at most 255.
  - 409 means "A business category named '…' already exists". Names are compared ignoring case.
- **Edit**: `PUT /business/categories/{id}` with the same body. Only the fields sent change, so sending `{ active: false }` deactivates without touching the name.
- **Activate or deactivate**: a toggle using `PUT` with `{ active: true | false }`. A deactivated category disappears from the registration form, but businesses already in it keep it. Confirm before deactivating a category with `businessCount > 0`.
- **Delete**: `DELETE /business/categories/{id}`.
  - Show the action only when `businessCount` is 0.
  - If the server still returns 409 (someone registered in the meantime), show its message, which suggests deactivating instead, and reload the list.
  - Ask for confirmation first.

After any change, reload the list. The registration form reads categories when it opens, so it does not need a live update.

The portal starts with 15 default categories (Agriculture, Construction, E-commerce, Education, Entertainment, Financial Services, Healthcare, Hospitality, Manufacturing, Real Estate, Retail, Services, Technology, Transportation, Utilities). Do not hardcode these anywhere: always read them from the API.

## Older endpoints

`POST /business/businessType` and `GET /business/businessTpes` (sic) still work and now include `id` and `active`, but switch any use of them to the `/business/categories` endpoints above.

## Checks before you finish

- Registering with an LGA, ward and category succeeds, and the business list shows them.
- Changing the LGA clears the ward and reloads the ward list.
- A deactivated category no longer appears on the form, but still shows on businesses that use it.
- A citizen or staff member does not see the Business categories page, and the route redirects away.
- Old businesses show "Not recorded" for location and category.
