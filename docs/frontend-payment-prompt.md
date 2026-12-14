# Prompt for the frontend

Copy everything below the line into the assistant working on the portal repository.

---

Add Paystack payment to our citizen portal, and update the officer and super admin screens to match. The backend is finished; do not change the API. First read the existing code and follow its conventions for API calls, auth, routing, state, forms and styling. Reuse existing components.

## The flow

1. A citizen logs in, picks an application type and submits the form.
2. On success they go to a payment summary, then are redirected to Paystack.
3. Paystack sends them back to `/payment/callback`, where we confirm the payment.
4. An officer can review only after payment.
5. A super admin approves after review.
6. The citizen views and prints the permit.

All requests send `Authorization: Bearer <token>`. Amounts are in naira. **Never send an amount to the API and never treat a redirect from Paystack as proof of payment**: only the API decides whether something is paid. No Paystack key or Paystack script is needed in the frontend.

## Submitting

These endpoints now return a `payment` object:

| Form | Endpoint | Where `payment` is |
|---|---|---|
| Business registration | `POST /business/register` | `data.payment` |
| Business renewal | `POST /business/renewals` | `data.payment` |
| Environmental permit | `POST /api/environment/apply` | `data.payment` |
| Environmental renewal | `PUT /api/environment/renew` | `data.payment` |
| School | `POST /api/education/register-school` | `payment` |
| Lesson centre | `POST /api/education/register-lesson-centre` | `payment` |
| Health facility | `POST /api/health/register-facility` | `payment` |
| Research ethics | `POST /api/health/register-research` | `payment` |
| Customary land, one step | `POST /api/land/submit-customary` | `payment` |
| Customary land, two steps | `POST /api/land/submit-customary-data` | `payment` (upload the files with `formId` before going to payment) |

```ts
type PaymentInfo = {
  trackingReference: string;      // "TRK-1A2B3C4D"
  serviceType: string;            // "COMMERCE_BUSINESS", ...
  amount: number | null;          // null = fee not set up yet
  currency: "NGN";
  paymentStatus: "UNPAID" | "PAID";
};
```

`authorizationUrl` has been removed from the business and environment responses. Remove any code that uses it.

## Payment API

Responses are wrapped as `{ status, message, data }`.

- `GET /api/payment/fees` → `[{ serviceType, name, amount, currency }]`. Show the fee on each form before it is submitted.
- `POST /api/payment/applications/{trackingReference}/initialize` (no body) → `Payment`. Use it for both "Pay now" and "Retry payment".
- `GET /api/payment/verify/{reference}` → `Payment`
- `GET /api/payment/my-payments?page=0&size=10` → a page of `Payment`, newest first

```ts
type Payment = {
  reference: string;              // "PAY-..."
  trackingReference: string;
  serviceType: string;
  serviceName: string;            // "Business Registration"
  amount: number;
  currency: "NGN";
  status: "PENDING" | "SUCCESS" | "FAILED";
  authorizationUrl: string | null; // only while PENDING
  channel: string | null;
  message: string | null;
  paidAt: string | null;
  createdAt: string;
};
```

## Build

1. **Payment summary page**, `/payment/:trackingReference`, shown after every successful submission. Show the service, reference and amount, with a "Pay now" button and a "Pay later" link to My Applications. "Pay now" calls `initialize`:
   - `SUCCESS`: an earlier payment went through. Show the success state; do not redirect.
   - `PENDING`: `window.location.assign(authorizationUrl)`.
   - Disable the button while the request is running.
   - If the amount is null, say the fee is not available yet and disable the button.
   - The page must survive a refresh. Without the submission response, load the details from `GET /api/tracking/{trackingReference}` and the amount from the fees endpoint by matching `serviceName` to the fee's `serviceType`.
2. **Callback page**, `/payment/callback`. Paystack adds `?trxref=...&reference=...`. Call `verify` with `reference`:
   - `SUCCESS`: confirmation with amount, reference and date, and a link to the application.
   - `PENDING`: the applicant may have cancelled, or their bank may be slow. Check again every 3 seconds, up to 5 times, then show "We haven't confirmed your payment yet" with "Check again" and "Continue payment".
   - `FAILED`: show `message` and a "Try again" button that calls `initialize` with `trackingReference`.
   - If the login has expired, send them to log in and then back to this exact URL, query string included.
3. **My Applications** (`GET /api/tracking/my-applications`, and `GET /api/tracking/{trackingReference}` for details). Both now include `actionType`, `paymentStatus` (`"UNPAID" | "PAID" | null`) and `permitAvailable`:
   - Add a payment badge. Null means no online payment is required, so show no badge.
   - `UNPAID`: show "Pay now".
   - `permitAvailable: true`: show "View / print permit".
4. **Permit viewing.** `GET /api/tracking/{trackingReference}/permit` returns a PDF and needs the auth header, so a plain link will not work. Fetch it as a blob, open it with `URL.createObjectURL`, and revoke the URL afterwards. This works for every application type.
5. **Payment history page** using `my-payments`.
6. **Officer inspection list and detail** (`/inspection/...` endpoints). Each inspection now has `paymentStatus` and `trackingReference`:
   - Add a Payment column and a paid/unpaid filter.
   - While `UNPAID`, disable all review actions and show "Awaiting payment".
   - Officers set the status with `PUT /inspection/{id}/status`, body `{ "newStatus": "UNDER_REVIEW" | "REVIEWED" | "VERIFIED" | "REJECTED", "updatedBy": "<officer name>", "notes": "..." }`. Do not offer Approve to officers.
7. **Super admin approval.** Show "Approve" only to users whose token `roles` include `SUPERADMIN`, and only when the inspection is `REVIEWED` or `VERIFIED`. For every type, use `PUT /inspection/{id}/status` with `newStatus: "APPROVED"`. The permit is generated automatically, so remove any input for a permit URL.
8. **Fee settings** (super admin or admin): list `GET /revenue/all`, create `POST /revenue/create`, edit `PUT /revenue/{id}`, body `{ name, revenueHeadCode, amount }`. Choose `revenueHeadCode` from the `serviceType` values returned by `GET /api/payment/fees`, and highlight the ones whose amount is null.

## Errors

Show the response's `message`.

| Status | Meaning |
|---|---|
| 402 | Not paid yet, so it cannot be reviewed |
| 403 | The user's role does not allow this |
| 404 | Not found, or belongs to someone else |
| 409 | Already paid, no fee set, not reviewed yet, or not eligible for renewal |
| 502 / 503 | Paystack unavailable; offer a retry |

## Check before finishing

Using Paystack test mode, confirm that: a successful payment marks the application as paid; cancelling at Paystack leaves it unpaid and payable; refreshing the callback page is harmless; double-clicking "Pay now" starts one checkout; an officer cannot act on an unpaid application; and the permit opens and prints after approval. Add tests in line with the project's existing ones, then list the files you changed and anything in the API that did not match this description.
