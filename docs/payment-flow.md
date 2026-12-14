# Application payment flow (Paystack)

```
submit form ──> UNPAID ──Paystack──> PAID ──officer──> REVIEWED / VERIFIED ──super admin──> APPROVED ──> permit PDF
```

1. **Submit.** The application is saved, a `TRK-…` tracking record and an inspection are created (`paymentStatus = UNPAID`), and the response includes `payment.trackingReference` and `payment.amount`.
2. **Pay.** The portal calls `initialize` with the tracking reference and redirects to Paystack. Calling it again resumes an unfinished checkout instead of creating a second one.
3. **Confirm.** Either the portal's callback page (`verify`) or Paystack's webhook confirms the payment, whichever arrives first. Both re-check with Paystack, and the amount and currency must match.
4. **Review.** An officer can change the inspection status only once `paymentStatus` is `PAID`; before that the API returns 402.
5. **Approve.** Only a super admin can approve, and only from `REVIEWED` or `VERIFIED`. Approval generates the permit.
6. **Print.** The applicant opens `GET /api/tracking/{trackingReference}/permit`. If the stored PDF is missing (for example after a redeployment, or for approvals made before permits were generated), it is rebuilt with the original issue date.

Records created before online payment have a null `paymentStatus` and can be processed without paying.

## Setup before going live

1. Set environment variables on the server: `PAYSTACK_SECRET_KEY` and `PAYSTACK_CALLBACK_URL` (the portal page, e.g. `https://<portal>/payment/callback`).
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
