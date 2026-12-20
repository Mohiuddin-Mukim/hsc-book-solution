# HSC Academic Solution — Student Web

A Next.js 15 App Router student website for the existing HSC Academic Solution Spring Boot API. The website is **online-only**. It contains no service worker, offline cache, chapter download, or offline entitlement implementation. The Android app remains the supported way to download chapters for offline reading.

## Stack

- Next.js 15 App Router + TypeScript
- Tailwind CSS v4 + shadcn/ui-style local primitives (`components/ui`)
- next-themes (system preference + persisted light/dark choice)
- Custom Bangla/English i18n (`lib/i18n.ts`, Zustand persistence)
- MathJax 3 TeX/CHTML via CDN (online reader)
- TanStack Query, Zustand, Framer Motion, Lucide

## Run locally

1. Start PostgreSQL and the existing Spring Boot API on `http://localhost:8080`.
2. Configure backend CORS to allow the Next.js origin and existing manual portal origin:

   ```ini
   CORS_ORIGINS=http://localhost:3000,http://localhost:5173,http://localhost:5174
   ```

3. Create `student-web/.env.local` from `.env.example` and configure the API URL, Google client ID (if Google sign-in is enabled), Play Store URL, and support email.
4. Install and run:

   ```bash
   cd student-web
   npm install
   npm run dev
   ```

5. Open `http://localhost:3000`.

## Existing manual payment portal

The repository already contains a separate Vite application in `../payment-portal`. It is intentionally reused (and now shares the Bangla/English language preference) because the backend's `ManualPaymentService` returns a portal URL with a `?token=...` query parameter and the backend default is `MANUAL_PAYMENT_PORTAL_BASE_URL=http://localhost:5174`.

Run it separately:

```bash
cd payment-portal
# set VITE_API_BASE_URL=http://localhost:8080/api/v1 in .env.local
npm install
npm run dev -- --host 0.0.0.0
```

Keep the backend `MANUAL_PAYMENT_PORTAL_BASE_URL` pointed at the running portal origin. The student website opens the exact `portalUrl` returned by the backend; it does not fabricate payment instructions or transaction references.

## Production deployment notes

- Set `NEXT_PUBLIC_API_BASE_URL` to the API origin only (no `/api/v1` suffix).
- Configure backend `CORS_ORIGINS` with the exact production frontend origin.
- The current backend sets an HttpOnly refresh cookie with `SameSite=Lax` and `Path=/api/v1/auth`. Prefer deploying the web app and API on the same site (for example `learn.example.com` and `api.example.com`) or behind a same-origin reverse proxy. A genuinely cross-site deployment needs a backend cookie policy change (`SameSite=None; Secure`) plus an appropriate CSRF strategy; changing only frontend fetch options cannot fix that.
- Set `NEXT_PUBLIC_GOOGLE_CLIENT_ID` and backend `GOOGLE_WEB_CLIENT_ID` to the same authorized web OAuth client ID. Add the production site to Google OAuth authorized origins.
- Set `NEXT_PUBLIC_PLAY_STORE_URL` to the official Android app listing and `NEXT_PUBLIC_SUPPORT_EMAIL` to the real support mailbox.
- Configure `MANUAL_PAYMENT_PORTAL_BASE_URL` on the backend to the deployed existing Vite payment portal.
- Serve the site over HTTPS. Keep API secrets, SMTP credentials, payment credentials, JWT secrets and Google server-side configuration out of `NEXT_PUBLIC_*` variables.

## Authentication and token handling

- Login/register use `/api/v1/auth/login` and `/api/v1/auth/register` with `X-Client-Type: WEB`.
- The access JWT is held in browser localStorage; the refresh token is issued by the backend as an HttpOnly cookie and rotated through `/api/v1/auth/refresh`.
- On every browser start, the app waits for Zustand hydration and validates `/auth/me`; if the access JWT is absent or expired, it attempts refresh-cookie rotation first. Persisted display-name state is not shown until server validation succeeds.
- Authenticated requests attach `Authorization: Bearer ...`; on a 401 response the API client attempts one refresh and retries once. If validation/refresh fails, the access token and persisted user state are cleared and the header returns to the signed-out state.
- Logout calls `/api/v1/auth/logout` and clears the browser access token and persisted user state. Google sign-in and password sign-in both mark the session as ready only after a successful auth response.
- Refresh-cookie behavior depends on the production same-site/CORS configuration described above.

## Routes

| Route | Purpose |
|---|---|
| `/` | Public marketing landing page + dynamic active plans |
| `/login`, `/register`, `/forgot-password`, `/reset-password` | Student authentication and OTP reset |
| `/plans`, `/plans/[planId]` | Public plan catalogue and plan details |
| `/dashboard` | Student dashboard, access summary, recent bookmarks and local continue-reading shortcut |
| `/library` and nested routes | Subject → paper → book → editions/chapters → blocks/questions |
| `/reader/[questionId]` | MathJax reader, media zoom, MCQ practice selection, language switch, bookmark/note, previous/next |
| `/search` | Question text/number search and subject/paper/chapter/type/difficulty/language filters |
| `/bookmarks` | Detailed bookmarks, search, note editing and removal |
| `/checkout` | Single Payment option using the manual-payment portal handoff |
| `/transactions` | Transaction history and live order-status polling when an order ID is present |
| `/profile`, `/devices` | Profile/avatar/password/language, plan, transaction summary and device listing |
| `/support`, `/privacy`, `/terms` | Help and policy pages |

## API integration map (verified against the supplied backend source)

- Auth: `/auth/register`, `/auth/login`, `/auth/google`, `/auth/refresh`, `/auth/logout`, `/auth/me`, `/auth/password-reset/*`
- Public catalogue: `/catalog/subjects`, `/catalog/subjects/{id}/papers`, `/catalog/subjects/{id}/books`, `/catalog/books/{id}/editions`, `/catalog/papers/{id}/chapters`, `/catalog/chapters/{id}/topics`
- Reader/access enforcement: `/catalog/chapters/{id}/content`, `/catalog/chapters/{id}/practice`, `/catalog/questions/{id}`. The backend's `ContentAccessService` guards chapter content and question details; a 403/402 is rendered as a plan paywall.
- Search: `/catalog/search` (backend supports `q`, subject, paper, chapter, language, type and difficulty)
- Bookmarks: `/student/bookmarks`, `/student/bookmarks/detailed`, `/student/bookmarks/{questionId}`, `/student/bookmarks/{bookmarkId}/note`
- Commerce: `/plans`, `/plans/{id}`, `/student/plans`, `/student/checkout`, `/student/manual-payment-portal`, `/student/orders`, `/student/orders/{id}`, `/student/transactions`, `/student/transactions/{id}/detail-link`, `/payment-detail/{token}`, `/payment-portal/{token}` (the last two are consumed by the existing payment portal)
- Profile/security: `/student/profile`, `/student/profile/password`, `/student/profile/avatar`, `/student/devices`, `/student/device-policy`
- Media: `/media/{assetId}` fetched with the access JWT for protected media.

## Known backend contract gaps (not fabricated in the frontend)

These are not implemented by the supplied Spring API, so the website does not pretend they are available:

1. **Email verification actions:** profile exposes `security.emailVerified`, but there are no student verification/resend endpoints in the supplied controllers. The profile shows the status only.
2. **Web-device registration/revocation:** the device service registers Android sessions (`platform=ANDROID`). The website can list those devices, but cannot safely label its browser session as a registered device or revoke a specific browser session. The website supports current-session logout only.
3. **Support tickets:** no student support-ticket endpoint exists. The support form opens the user's configured email client (`NEXT_PUBLIC_SUPPORT_EMAIL`); it is not represented as a backend ticket.
4. **Board/year search filters:** `/catalog/search` does not accept board/year parameters. The search UI exposes all filters the API currently supports; board/year badges are shown in the reader where question metadata is available.
5. **Server-side reading progress:** no last-read/progress endpoint is present. “Continue reading” is a browser-local shortcut only; it is not synced between devices.
6. **Localized backend errors:** generic network/HTTP fallback messages are bilingual, but validation and exception text authored by Spring is displayed verbatim because the API does not return localized message keys. Add stable error codes or `messageBn/messageEn` for full bilingual error copy.
7. **Plan translations:** `PlanResponse` exposes one `name` and one `description`, not localized fields. The UI labels are bilingual, while the plan text is rendered exactly as configured by the admin.
8. **Edition-specific chapter mapping:** the supplied catalogue maps chapters to papers, not directly to editions. The web page displays edition metadata and the paper's chapter list.

The complete evidence and required backend changes are listed in `../docs/student-web/API_GAPS.md`. These capabilities need corresponding backend API contracts before they can be fully wired without inventing endpoints.

## Quality checks

```bash
npm run typecheck
npm run lint
npm run build
```

The project archive was created in an environment where npm dependency installation timed out, so a full Next.js build and browser/device end-to-end test could not be completed here. TypeScript/TSX transpilation (syntax diagnostics) was run across the source files; see `../docs/student-web/TEST_RESULTS.md` for the patch-level verification record.

## Student website update notes (2026-12)

- Checkout now exposes one neutral **Payment (পেমেন্ট)** option and routes only to `/student/manual-payment-portal`; gateway checkout is not offered in the website UI. The backend gateway endpoint is not changed by this frontend-only package.
- The top navigation includes **Last Payment Status**, which loads the student's transaction list on demand and displays the latest transaction summary/status in a modal. The full transaction history remains available.
- Profile avatar presentation is larger, circular, cropped with `object-fit: cover`, and uses a subtle border/shadow.
- The detailed Make Payment instructions are rendered by the separately deployed Vite `payment-portal/` application, which was not included in the supplied `student_web.zip`. Therefore that portal's line-break/list formatting cannot be changed or verified from this source archive; its source must be supplied for that final formatting fix.
- Persistent sessions still depend on the backend's HttpOnly refresh cookie and the same-site/CORS/Secure cookie deployment settings above. A frontend cannot extend the backend refresh-token lifetime or keep a session alive after server-side revocation/expiry.
