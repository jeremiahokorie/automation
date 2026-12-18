# Prompt for the frontend: payment return page and "I have paid"

Copy everything below the line into the assistant working on the portal repository.

---

Fix the application payment flow so a successful Paystack payment always shows as paid in the portal, and the applicant is brought back to the portal they paid from. The backend is finished; do not change the API. First read the existing code and follow its conventions for API calls, auth, routing, buttons, toasts and styling. Find the existing "Pay" action and the payment callback page (if there is one) and change them rather than adding parallel versions.

All requests need `Authorization: Bearer <token>`. Responses are wrapped as `{ status, message, data }`. Errors come back as `{ status, message }`: show `message` to the user.

## Background: what was wrong

- Paystack returned applicants to a fixed address (`https://eprocess.space/payment/callback`), not to the portal they started from. On local and staging portals the applicant never came back.
- The portal only learns about a payment when its callback page calls `verify`. If the applicant closed the tab, or the callback page was missing, the application stayed **UNPAID** even though the money was taken.

The backend now also re-checks unfinished payments with Paystack every 5 minutes, so a missed return fixes itself. The portal should still do the three things below so the applicant sees the result straight away.

## The payment object

Returned by every endpoint below as `data`:

```ts
type PaymentResponse = {
  reference: string;            // "PAY-…", Paystack's reference
  trackingReference: string;    // "TRK-…", the application
  serviceType: string;          // e.g. "COMMERCE_BUSINESS"
  serviceName: string;          // e.g. "Business Registration"
  amount: number;               // naira
  currency: string;             // "NGN"
  status: "PENDING" | "SUCCESS" | "FAILED";
  authorizationUrl: string | null;   // Paystack checkout, only while PENDING
  channel: string | null;       // e.g. "card"
  message: string | null;       // Paystack's message, or why it failed
  paidAt: string | null;
  createdAt: string;
};
```

Applications (`GET /api/tracking/my-applications`, `GET /api/tracking/{trackingReference}`) have `paymentStatus`: `"UNPAID"`, `"PAID"`, or `null` (old records that need no payment).

## 1. Starting a payment: send the return page

`POST /api/payment/applications/{trackingReference}/initialize` now takes an optional JSON body:

```json
{ "callbackUrl": "<window.location.origin>/payment/callback" }
```

- Always send it, built from `window.location.origin`, so each portal (local, staging, live) gets its applicants back.
- The site must be on the backend's allowed list, or the call fails with **400** "callbackUrl must be a page on the portal". If you see that on a new domain, the backend's `PAYSTACK_ALLOWED_CALLBACK_ORIGINS` needs that site; do not drop the field to work around it.
- Response handling (unchanged):
  - `status === "PENDING"`: redirect the whole page with `window.location.href = data.authorizationUrl`. Do not open it in a new tab, popup or iframe; Paystack can only return the applicant in the same tab.
  - `status === "SUCCESS"`: an earlier attempt was already paid. Do not redirect; show "Payment received" and refresh the application.
  - **409** "already been paid for": refresh the application; it is paid.
  - **409** "No fee has been set …" or **409** "does not require online payment", and **502/503**: show `message`.

## 2. Callback page: `/payment/callback`

Create this route if it doesn't exist, or check the existing one does all of this. It must be reachable by a signed-in applicant (keep their session; Paystack returns in the same tab).

1. Paystack opens it as `/payment/callback?trxref=PAY-…&reference=PAY-…`. Read `reference` (fall back to `trxref`).
2. Call `GET /api/payment/verify/{reference}` and show a loading state ("Confirming your payment…").
3. By `data.status`:
   - `SUCCESS`: "Payment received", with the amount, service name and `trackingReference`, and a button to the application (or the applicant's applications list).
   - `PENDING`: Paystack hasn't finished (common with bank transfer and USSD). Say "We're waiting for confirmation from Paystack." Retry `verify` every 5 seconds, up to about 1 minute, then show the "I have paid" button from section 3 and a link back to the application. Do not show a failure.
   - `FAILED`: show `data.message` (e.g. the amount didn't match) and a "Try again" button that starts a payment again (section 1).
4. **404** "Payment not found": the reference belongs to another account or is wrong. Show `message` and a link to the applicant's applications.
5. Without a `reference` in the URL, send the applicant to their applications list.

## 3. "I have paid" on unpaid applications

New endpoint: `POST /api/payment/applications/{trackingReference}/confirm` (no body). It checks with Paystack straight away and returns the application's latest payment.

- On every application with `paymentStatus === "UNPAID"` (list row and details page), next to "Pay", add a secondary button **"I have paid"** (or "Check payment").
- On click: show a loading state, call `confirm`, then:
  - `SUCCESS`: toast "Payment confirmed" and reload the application so it shows **PAID** and the next steps.
  - `PENDING`: "We haven't received confirmation from Paystack yet. If you paid, it will update within a few minutes." Keep the button.
  - `FAILED`: show `data.message`.
  - **404** "No payment has been started for this application": "You haven't started a payment for this application yet." and highlight "Pay".
- Also call `confirm` once, quietly (no toast unless `SUCCESS`), when the application details page opens for an `UNPAID` application that the applicant has tried to pay before (any payment for it in `GET /api/payment/my-payments`). This covers applicants who closed the tab after paying.
- Disable the button while a request is running so it can't be sent twice.

## Do not change

- The other request and response shapes and field names.
- Where `paymentStatus` is read from; the backend sets it, so never mark an application paid in the portal without one of these responses.

## Check before finishing

- Starting a payment sends `callbackUrl` with the current site, and the browser goes to Paystack in the same tab.
- After a test payment you land on `/payment/callback` on the same portal, and it shows "Payment received".
- Closing the Paystack tab after paying, then opening the application and clicking "I have paid", shows it as paid.
- A `PENDING` result on the callback page keeps retrying and then offers "I have paid" without showing an error.
- "I have paid" on an application with no payment shows the "haven't started a payment" message.
- No new console errors, and the existing Pay flow on applications with `paymentStatus: null` is unchanged (no Pay or "I have paid" buttons).
