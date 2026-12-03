# Password Reset OTP + Payment Deduplication / Transaction Sync Review

## Baseline inspected

This patch is based on the supplied `combined.zip` codebase. The current project already contains the Phase 13 manual MFS payment flow, Phase 14 device/session policy, Phase 15 analytics, and the existing Google/preferred-version work (`V16`). `V16` is not duplicated or modified by this patch.

## 1. Forgot Password architecture

### Flow
1. `POST /api/v1/auth/password-reset/request-otp`
2. Backend normalizes/validates email and returns a non-enumerating message.
3. For an active account, a cryptographically random 6-digit OTP is generated and stored only as a server-side hash.
4. OTP expires after 10 minutes.
5. Resend cooldown is 60 seconds; maximum 3 codes per account per 15 minutes plus an IP-level abuse limit.
6. `POST /verify-otp` checks expiry, single-use state and max attempts. Five wrong attempts lock that OTP.
7. A successful verification creates a random, short-lived reset token. The token is stored only as a hash and is valid for 10 minutes.
8. `POST /reset` accepts the reset token and new password, changes the BCrypt password, marks the email verified, consumes the reset session, and revokes existing refresh tokens.

### Security decisions
- No password-reset token is sent in an email link.
- OTPs are never stored in plaintext.
- Reset tokens are never stored in plaintext.
- The reset token is single-use.
- A reset does not create an authenticated session automatically.
- Existing sessions are revoked after a successful password change.
- The request response does not disclose whether an email belongs to an account.
- OTP verification and password reset are transactional and row-locked.

## 2. Payment deduplication

### Gateway checkout
The previous checkout path protected only against an active entitlement and repeated use of the same idempotency key. A new idempotency key could therefore create a second pending checkout for the same user/plan.

The corrected flow takes a PostgreSQL transaction advisory lock for `user + plan`, then checks:
- active entitlement -> return the existing purchased state;
- pending gateway payment -> return the existing order and persisted provider checkout URL;
- otherwise -> create a new order/payment.

The provider checkout URL is now persisted in `payment.checkout_url` so a second click can reopen the same provider flow instead of creating another payment.

### Manual MFS payment
The existing database already had a partial unique index for one `PENDING` manual request per user/plan. The application now also serializes portal initiation/submission with a PostgreSQL transaction advisory lock, so rapid double clicks are handled before the insert/check race can occur.

Rules:
- active subscription -> no new payment;
- pending manual request -> reuse the plan's payment flow instead of starting another request;
- rejected/failed/expired previous request -> new payment is allowed when there is no active entitlement and no pending request;
- expired approved entitlement does not permanently block repayment.

## 3. Android transaction history

The stale-status problem was caused by the screen loading transactions only when the Fragment was initially created. Returning from the browser did not necessarily trigger a fresh API call, so an old `Pending` object remained on screen.

The fix adds:
- reload on `onResume()`;
- pull-to-refresh;
- a transaction-detail link API call when an item is tapped;
- explicit Android labels for `Pending`, `Rejected`, `Expired`, `Failed`, `Paid`, and `Paid • Active`.

The browser detail page uses a short-lived opaque token. It does not expose an authenticated JWT or the user's credentials.

## 4. Browser transaction detail states

The browser page reports:
- PENDING: under review;
- APPROVED: active/paid;
- EXPIRED: previously approved entitlement has ended;
- REJECTED: rejection reason and admin message when available;
- FAILED: failed gateway/payment state;
- resubmission availability based on current entitlement + pending state.

A detail token expires after 15 minutes. The transaction itself is not modified by opening the detail page.

## 5. Migration

New migration: `V17__password_reset_and_payment_detail.sql`.

It adds:
- `password_reset_otp`;
- `payment_detail_session`;
- `payment.checkout_url`.

No existing migration is edited or duplicated.

## 6. Required environment variables

Password-reset email requires SMTP configuration:

- `MAIL_HOST`
- `MAIL_PORT` (default 587)
- `MAIL_USERNAME`
- `MAIL_PASSWORD`
- `MAIL_SMTP_AUTH`
- `MAIL_SMTP_STARTTLS`
- optional SMTP timeout variables shown in `.env.example`

The SMTP password belongs only on the backend/server. Do not put it in Android or React frontend configuration.

## 7. Validation note

The source files were statically inspected after modification. Full backend/Android builds could not be executed in this environment because Maven is not installed and the Gradle wrapper attempted to download Gradle from `services.gradle.org`, which is not reachable here. The payment portal already has its `node_modules` directory, but its local TypeScript installation is incomplete (`vite/client` type definitions are missing). These are environment/tooling limitations, not a claim that the code is build-green.
