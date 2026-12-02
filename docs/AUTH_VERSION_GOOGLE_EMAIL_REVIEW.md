# Authentication / Version / Google / Email hardening

## Root causes fixed
- Android did not proactively restore an expired access token on app resume; MainActivity treated any expired access token as a full logout.
- OkHttp could have multiple requests receive 401 at the same time. Because refresh-token rotation is single-use, a second authenticator call could attempt the already-revoked refresh token and clear the session.
- Refresh failures caused by transient network/server errors cleared local credentials.
- Public registration stored a generic `preferred_language` value (`bn`/`en`) although the product decision is an academic-version preference.

## Session model
- Access JWT: short-lived (15 min by default).
- Refresh token: long-lived (30 days by default), hashed in DB and rotated on every successful refresh.
- Android: encrypted-at-rest access+refresh tokens; refresh is attempted on startup/resume when access is near expiry.
- Android concurrent 401s: if another request has already replaced the access token, the authenticator reuses it instead of rotating the old refresh token again.
- Admin web: sessionStorage persists the in-memory auth state for tab reloads; refresh uses the HttpOnly cookie and is single-flight to prevent concurrent rotations.

## Preferred version
`app_user.preferred_version` is now `BANGLA_VERSION` or `ENGLISH_VERSION`. This is a user preference, not a separate subject.

The existing catalog already models content language at `question_version.language_code` / `solution_version.language_code`. Keep one subject (`PHYSICS`, `CHEMISTRY`, `HIGHER_MATH`) and localize/version content underneath it. Do not create Physics-BV and Physics-EV as separate subjects.

Mapping: `BANGLA_VERSION -> bn`, `ENGLISH_VERSION -> en`. The client should use the preference when requesting question detail/search and allow an explicit language/version switch.

## Google
Google ID tokens are verified server-side against the configured web client ID. The backend then creates the same HSC session (access JWT + rotated refresh token). Existing email accounts are linked to the verified Google identity; new Google users receive the STUDENT role and BANGLA_VERSION default.

## Required configuration
- `GOOGLE_WEB_CLIENT_ID` on the Spring Boot server.
- Android `google_web_client_id` string resource set to the same web client ID.
- Admin `VITE_GOOGLE_WEB_CLIENT_ID` set to the same web client ID.

Never ship the Google client secret to Android or the browser. The web client ID is not a secret.
