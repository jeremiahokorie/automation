# Application payment flow (Paystack)

```
submit form ──> UNPAID ──Paystack──> PAID ──officer──> REVIEWED / VERIFIED ──super admin──> APPROVED ──> permit PDF
```

1. **Submit.** The application is saved, a `TRK-…` tracking record and an inspection are created (`paymentStatus = UNPAID`), and the response includes `payment.trackingReference` and `payment.amount`.
2. **Pay.** The portal calls `initialize` with the tracking reference and redirects to Paystack. It can send `{ "callbackUrl": "<its own /payment/callback page>" }` so Paystack returns the applicant to the portal they came from; the site must be in `paystack.allowed-callback-origins` or the site of `paystack.callback-url`, otherwise 400. Without a body, `paystack.callback-url` is used. Calling it again resumes an unfinished checkout for the same callback page instead of creating a second one.
3. **Confirm.** The first of these marks the application paid. Each re-checks with Paystack, and the amount and currency must match:
   - the portal's callback page calls `GET /api/payment/verify/{reference}` (Paystack appends `?reference=` to the callback URL);
   - Paystack's webhook (`POST /api/payment/webhook`), which only works on a server Paystack can reach, not on `localhost`;
   - `POST /api/payment/applications/{trackingReference}/confirm`, for an "I have paid" button on an unpaid application;
   - a background check every 5 minutes of unfinished payments started in the last 48 hours (`paystack.reconcile.*`).
4. **Review.** An officer can change the inspection status only once `paymentStatus` is `PAID`; before that the API returns 402.
5. **Approve.** Only a super admin can approve, and only from `REVIEWED` or `VERIFIED`. Approval generates the permit.
6. **Print.** The applicant opens `GET /api/tracking/{trackingReference}/permit`. If the stored PDF is missing (for example after a redeployment, or for approvals made before permits were generated), it is rebuilt with the original issue date.

Records created before online payment have a null `paymentStatus` and can be processed without paying.

## Setup before going live

1. Set environment variables on the server: `PAYSTACK_SECRET_KEY` and `PAYSTACK_CALLBACK_URL` (the portal page, e.g. `https://<portal>/payment/callback`). If the portal runs on other sites too, list them in `PAYSTACK_ALLOWED_CALLBACK_ORIGINS` (comma separated, e.g. `https://portal.example,http://localhost:5173`).
2. In the Paystack dashboard, set the webhook URL to `https://<api-host>/api/payment/webhook`.
3. Create a fee for each service as a super admin. `revenueHeadCode` must be exactly one of the codes below; `amount` is in naira. Until a fee exists, applications can be submitted but not paid for.

```
POST /revenue/create   { "name": "Business Registration", "revenueHeadCode": "COMMERCE_BUSINESS", "amount": 15000 }
PUT  /revenue/{id}     same body, to change a fee
```

| Code | Application |
|---|---|
| `COMMERCE_BUSINESS` / `COMMERCE_BUSINESS_RENEWAL` | Business registration / renewal |
| `BASEPA_ENV` / `BASEPA_ENV_RENEWAL` | Environmental permit / renewal |
| `SCHOOL_REG`, `LESSON_CENTRE_REG` | Education |
| `HEALTH_FACILITY_REG`, `RESEARCH_ETHICS` | Health |
| `LANDS_CUSTOMARY`, `LANDS_STATUTORY` | Lands |

The `payments` table and new columns are created by Hibernate (`ddl-auto=update`) on startup.

## Operations

- "is a duplicate … a refund is due" in the logs: the applicant paid twice; refund one in the Paystack dashboard.
- "expected … but Paystack reports …" in the logs: wrong amount paid; the application stays locked.
