# Prompt for the frontend: Ministry of Transportation commercial vehicle licence

Copy everything below the line into the assistant working on the portal repository.

---

Add a new government service, **Commercial Vehicle Licence**, under the **Ministry of Transportation**. Citizens apply for a licence for a vehicle that carries passengers or goods for hire (taxi, bus, tricycle, truck, ...), upload its documents, pay, and renew it every year. Staff review, reject or approve it like every other application.

The backend is finished; do not change the API. First read the existing code and follow its conventions for API calls, auth, routing, guards, forms, file inputs, tables, status badges, toasts and styling. Build it the way the existing services with renewals (business registration, environment permit) and with uploads (customary land) are built, and reuse their components: the declaration and indemnity block, the LGA and ward pickers, the payment step, the permit download, the status badges and the staff review page. Do not build a second set.

All requests need `Authorization: Bearer <token>`. JSON responses are wrapped as `{ status, message, data }`; errors are `{ status, message }`, so show `message`.

## Who sees what

| Permission | Who has it by default | What it allows |
|---|---|---|
| `TRN_R` | citizens and staff | See licences: citizens only their own, staff with `INSP_R` everyone's |
| `TRN_W` | citizens and staff | Apply and renew |
| `TRN_A` | staff | Reject |
| (super admin) | super admins, global admins | Final approval |

Officers (`INSP_W` or `INSP_A`) mark a paid application as reviewed. Use the permissions from `GET /auth/me`, as the other services do. Add the service to the services list, the citizen dashboard and the staff navigation, under **Ministry of Transportation**, shown only to users who hold `TRN_R`.

## The licence

```ts
type VehicleCategory = "TAXI" | "BUS" | "MINIBUS" | "TRICYCLE" | "MOTORCYCLE" | "TRUCK" | "TANKER" | "OTHER";

type VehicleLicence = {
  id: number;
  licenceNumber: string | null;      // "MOT-CVL-000012", set on first approval and kept on renewal
  ownerName: string; ownerPhone: string; ownerEmail?: string; ownerAddress: string;
  localGovernmentId?: string; localGovernment?: string; wardId?: string; ward?: string;
  vehicleCategory: VehicleCategory;
  plateNumber: string;               // stored in upper case without spaces
  chassisNumber: string; engineNumber: string;
  make: string; model: string; yearOfManufacture: number;
  colour?: string; seatingCapacity?: number;
  route?: string; motorPark?: string; unionName?: string;
  status: "PENDING" | "UNDER_REVIEW" | "REVIEWED" | "VERIFIED" | "APPROVED" | "REJECTED" | "CANCELLED";
  isPayed: boolean;
  comment?: string;                  // the last decision's comment (for example the reason for rejecting)
  description?: string;              // what the applicant said they are applying for (single licence only)
  applicationDate?: string; approvalDate?: string; rejectionDate?: string;   // "yyyy-MM-dd"
  expiresAt?: string; renewedAt?: string; createdAt?: string;              // ISO date-time
  expired: boolean;                  // approved but past expiresAt: the owner should renew
  documents?: {                      // only on apply, renew and GET /{id}
    id: string; label: string; fileName: string | null; contentType: string | null;
    size: number | null; available: boolean;
  }[];
  payment?: { trackingReference: string; serviceType: string; amount: number | null; currency: string; paymentStatus: string };
                                     // only on apply and renew
};
```

Fields with no value are left out of the JSON, so treat a missing field as empty.

## Applying

`POST /api/transport/vehicle-licence/apply` as `multipart/form-data`:
- a part named **`data`**: the form as JSON, sent as a `Blob` with type `application/json` (the same way the customary land form is sent);
- one part per document, named by its id.

```ts
type VehicleLicenceRequest = {
  ownerName: string; ownerPhone: string; ownerEmail?: string; ownerAddress: string;
  localGovernmentId: string; wardId: string;
  vehicleCategory: VehicleCategory;
  plateNumber: string; chassisNumber: string; engineNumber: string;
  make: string; model: string; yearOfManufacture: number;
  colour?: string; seatingCapacity?: number;
  route?: string; motorPark?: string; unionName?: string;
  description: string;               // required, 20 to 2000 characters
  declarationAccepted: boolean;      // required, must be true
};
```

Documents (PDF, JPG or PNG, **1 MB or smaller** each):

| Part name | Label | Apply | Renew |
|---|---|---|---|
| `vehicleRegistration` | Vehicle registration papers | required | optional (replaces) |
| `proofOfOwnership` | Proof of ownership | required | optional (replaces) |
| `insuranceCertificate` | Insurance certificate | required | **required** |
| `roadworthinessCertificate` | Roadworthiness certificate | required | **required** |
| `ownerIdentification` | Owner's means of identification | required | optional (replaces) |
| `passportPhoto` | Owner's passport photograph | required | optional (replaces) |
| `unionMembership` | Union or association membership | optional | optional (replaces) |

Build the form in four steps or sections, as the other long forms do:
1. **Owner**: name, phone, email (optional), address, LGA and ward. Use the existing pickers: `GET /local-governments`, then `GET /wards/local-governments/{lgaId}/wards`.
2. **Vehicle**: category (a select with readable labels: Taxi, Bus, Minibus, Tricycle (keke), Motorcycle, Truck, Tanker, Other), plate number, chassis number, engine number, make, model, year of manufacture (a number from 1950 to next year), colour and seating capacity (optional, 1 to 100).
3. **Operation** (optional): route (for example "Aba - Umuahia"), motor park, union or association.
4. **Documents, description and declaration**: a file input for each document, with its label and "Required" or "Optional". Check the type and the 1 MB size in the browser before sending, with the same messages as the server. Then the existing **description** field and the existing **declaration and indemnity** block (`GET /api/declaration`, the hidden indemnity text and the confirmation checkbox), exactly as on every other form.

Check the required fields in the browser too, but always show the server's `message` when it refuses. Errors:
- **400**: the declaration ("Confirm the declaration and indemnity before you submit", "Describe what you are applying for ..."), a field ("Enter the plate number", "Choose the vehicle category", "Enter the year of manufacture, between 1950 and ...", "The seating capacity must be between 1 and 100"), the location, or a document ("Upload the insurance certificate, owner's passport photograph.", "Proof of ownership must be a PDF, JPG or PNG file.", "... must be 1 MB or smaller.", "'x' is not a vehicle licence document ..."). Nothing has been saved, so keep the form and the chosen files and let them fix it.
- **409**: the plate is already on record: "This vehicle is already licensed (MOT-CVL-...). Renew the licence instead" (link to that licence), "You already have an application for this plate number in progress", or "This plate number is already registered. Contact the Ministry of Transportation if it is yours". Only after a rejection can the same applicant apply again for the same plate; that reuses the rejected licence.

On success, go to the **existing payment step** with `data.payment.trackingReference` (`POST /api/payment/applications/{trackingReference}/initialize`), as after any other application. If no fee is set yet, that call returns **409** "No fee has been set for Commercial Vehicle Licence. Please contact support."; show it and leave the application on the "My licences" list as unpaid.

## My licences (citizen)

`GET /api/transport/vehicle-licence?page=0&size=10&sortBy=id&sortDir=desc&status=PENDING`. `status` is optional; `sortBy` is one of `id`, `createdAt`, `applicationDate`, `status`, `plateNumber`, `ownerName`, `expiresAt`; `size` is 1 to 100. The response is a Spring page (`content`, `totalElements`, `number`, `size`), as on the other paged lists.

Show a table or cards with plate number, make and model, category, licence number, status badge, expiry date and actions. Mark an **expired** licence (`expired: true`) clearly, and one that expires within 30 days as "Expires soon".

`GET /api/transport/vehicle-licence/summary` returns `{ total, pending, reviewed, approved, rejected }` for the dashboard cards (the caller's own, or everyone's for staff).

## Licence details

`GET /api/transport/vehicle-licence/{id}`: show every field in sections (Owner, Vehicle, Operation), the description, the status with the last `comment` (show it as the reason when `REJECTED`), the dates, and the documents.

Documents: `GET /api/transport/vehicle-licence/{id}/documents/{documentId}` returns the file inline. It needs the token, so fetch it as a blob and open it in the same viewer dialog as the application review page (PDF and images in the dialog, anything else downloaded). A document with `available: false` shows "Not uploaded" and no View button. **404** "This document was not uploaded" shows as a toast.

Actions:
- **Pay** while `isPayed` is false and the status is `PENDING`: the existing payment step with the tracking reference.
- **Download licence** when approved: `GET /api/transport/vehicle-licence/{id}/licence` returns a PDF (fetch it as a blob and save it as `vehicle-licence.pdf`). A suspended or revoked licence returns **403** with "This permit has been suspended" or "... revoked"; show that message instead of the button.
- **Renew** when approved (always offered, and highlighted when expired or expiring soon).
- **Apply again** when rejected: the apply form, filled in from this licence, with the plate number locked.

**403** "You can only view your own licences" and **404** "Vehicle licence not found" show the not-found state with a link back.

## Renewing

`POST /api/transport/vehicle-licence/{id}/renew` as `multipart/form-data`, with a `data` part:

```ts
type VehicleLicenceRenewalRequest = {
  route?: string; motorPark?: string; unionName?: string;   // blank keeps the stored value
  description: string;                                      // required, 20 to 2000 characters
  declarationAccepted: boolean;                             // required, must be true
};
```

and the document parts: a new **insurance certificate** and **roadworthiness certificate** are required; any other document sent replaces the stored one.

Show the vehicle (read-only), the three operation fields pre-filled, the two required uploads, an "Update other documents" section with the rest, then the description and the declaration block. On success, go to the payment step with `data.payment.trackingReference`; the licence shows `PENDING` until the renewal is approved, and the last approved licence can still be downloaded meanwhile.

Errors: **409** "Only an approved licence can be renewed"; **403** "You can only renew your own licence"; **400** as for applying (for example "Upload the roadworthiness certificate.").

## Staff

- **List**: the same list endpoint returns everyone's licences for staff with `INSP_R`. Add a status filter, and search by plate number on the page if the list is client-side, as on the other staff lists.
- **Review**: paid licences also appear in the inspection queues. Link each row to the existing **application review page** (`/inspection/{id}/review`), which shows a vehicle licence with its sections and documents. On the licence details page, staff can also open the documents directly.
- **Decisions** on the licence details page, each with a comment dialog, all taking `{ comment }`:
  - **Mark as reviewed**: `PUT /api/transport/vehicle-licence/{id}/review`, for officers (`INSP_W` or `INSP_A`), while the status is `PENDING` and the licence is paid.
  - **Reject**: `PUT /api/transport/vehicle-licence/{id}/reject`, for `TRN_A`; the comment is required ("Give the reason for rejecting").
  - **Approve**: `PUT /api/transport/vehicle-licence/{id}/approve`, for super admins only, once the status is `REVIEWED`. Anyone else gets **403** "Only a super admin can give final approval".
  - **402** "This application cannot be processed until the applicant has paid" and **409** "An officer must review this application before it can be approved" show as toasts.
  - Reload the licence after any decision.
- Global admins can also decide these from the existing **Pending approvals** page (override); nothing extra is needed there.
- Approved licences appear in the existing **permit registry** (`/api/permits`) with the owner's name as the holder, so the registry's filters and actions work for them unchanged. If the registry has a service filter, add "Commercial Vehicle Licence" (`TRANSPORT_VEHICLE_LICENCE`) and its renewal (`TRANSPORT_VEHICLE_LICENCE_RENEWAL`).

## Labels

Wherever the portal maps service ids to names (tracking, payments, permits), add:
- `TRANSPORT_VEHICLE_LICENCE`: "Commercial Vehicle Licence"
- `TRANSPORT_VEHICLE_LICENCE_RENEWAL`: "Commercial Vehicle Licence Renewal"

## What does not change

Every existing endpoint, field and page is unchanged. The citizen's tracking page (`GET /api/tracking/...`), the payment step, the inspection queues, the review page, Pending approvals and the permit registry pick the new service up as they are; only add the labels and links above.

## Check before you finish

- The service appears under Ministry of Transportation only for users with `TRN_R`; apply and renew only for `TRN_W`.
- The form sends `data` as JSON plus one part per document, refuses bad files in the browser, and keeps everything when the server refuses.
- The description and the declaration block are on both the apply and renew forms, exactly as on the other services.
- Apply and renew both lead to the payment step with the returned tracking reference.
- Expired and expiring-soon licences are marked, and Renew asks for new insurance and roadworthiness certificates.
- Documents and the licence PDF are fetched with the token as blobs.
- Officers mark as reviewed, `TRN_A` rejects with a reason, only super admins approve, and the page reloads after each.
- No value is rendered as HTML.
