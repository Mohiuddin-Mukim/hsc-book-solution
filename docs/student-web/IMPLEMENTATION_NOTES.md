# Student Web implementation notes

## Security boundaries

- Access JWT: browser localStorage (explicitly permitted fallback in the request); refresh token: backend-managed HttpOnly cookie.
- API requests use `credentials: include`, `Authorization: Bearer`, and `X-Client-Type: WEB`.
- A 401 triggers one refresh attempt and one retry. Logout revokes the current refresh token through the existing auth endpoint.
- Media is fetched as an authenticated Blob; the UI does not place a bearer token in media URLs.
- Math content is assigned as text, not injected as HTML, before MathJax typesetting.
- Payment URLs and manual portal tokens are taken from backend responses, not constructed from guessed order/payment identifiers.

## Online-only boundary

No service worker, Cache API, IndexedDB content store, offline manifest, download queue, background sync or entitlement grace/offline mechanism is included. The only local persistence is auth/language/theme state and the last-opened question shortcut. The landing page, dashboard and help page direct offline-reading users to the Android app.

## Language behavior

- UI language defaults to Bangla and persists in Zustand/localStorage.
- The reader has a separate question-language switch so changing the question version does not unexpectedly change all interface labels.
- Chapter content, question detail and search requests include the selected language query parameter.
- The backend's current plan DTO has one language for name/description; the website displays that configured text unchanged.

## Commerce behavior

- Plan prices and included book IDs come from `/plans` and `/plans/{id}`.
- Automated checkout uses `/student/checkout` and opens the returned checkout URL in a new tab while the web app polls the order status.
- Manual checkout uses `/student/manual-payment-portal` and opens the exact `portalUrl` returned by the backend. The existing Vite payment portal handles MFS instructions, TrxID submission, pending review, and read-only transaction detail links.
- Transaction history and order status are read from the existing student commerce endpoints.
