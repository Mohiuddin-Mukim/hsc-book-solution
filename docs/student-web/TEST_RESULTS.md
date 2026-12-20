# Student Web patch verification

## Completed

- Inspected the supplied monorepo archive and enumerated the existing Spring Boot student-facing controller mappings and DTOs.
- Confirmed the public catalogue uses `ContentPageResponse.items` (not Spring `Page.content`) and adapted the API page helper to accept both `items` and `content`.
- Confirmed auth refresh uses an HttpOnly `refresh_token` cookie for non-Android clients and uses `X-Client-Type: WEB`.
- Confirmed CORS currently allows `Authorization`, `Content-Type`, `X-Correlation-Id`, and `X-Client-Type`; the web client does not send an unapproved `Accept-Language` header. It passes `language` as query parameters on content/search requests.
- Confirmed manual portal creation returns the configured portal URL with `?token=...`; the website opens that backend-provided URL and reuses the existing `payment-portal/` app. The existing portal now shares the `hsc_language` preference and offers a Bangla/English switch.
- TypeScript/TSX syntax transpilation: 61 `.ts`/`.tsx` files checked across `student-web/` and the modified `payment-portal/src/`, zero syntax diagnostics.
- Patch contents are new student-web project files plus student-web integration documentation and a root README addition.

## Not run / not claimed

- `npm install` timed out in this environment; no `node_modules` were installed.
- `npm run typecheck`, ESLint, `next build`, browser E2E, live API integration and payment-provider tests were not run.
- No backend code or database migrations were changed.
- Google Sign-In requires a real Google Web OAuth client ID and matching backend `GOOGLE_WEB_CLIENT_ID` configuration.
- MathJax is loaded from jsDelivr and therefore requires internet access; this is consistent with the online-only web requirement.

Run the commands in `student-web/README.md` on a network-enabled machine before deployment.
