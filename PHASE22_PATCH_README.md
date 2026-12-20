# Phase 22 Patch — Admin Operations, Filtering, Bookmarks, Audit & Branding

Base: `combine(1).zip` (the uploaded project only).

## Included
- Correct subject-scoped paper query and paper-scoped active chapter query.
- Question source/year metadata fields, admin editor controls, legacy bulk JSON import support, and bookmark badge metadata (with board/year fallback).
- Super Admin-only staff creation/list/role assignment endpoints and Admin Staff & Roles page.
- Audit Log page with actor roles, actions, entity IDs, before/after JSON, timestamp, correlation ID, and filters; dashboard Audit Ready card now links to it.
- Web SVG brand/splash assets and Android vector logo/splash window background.
- Detailed `docs/phase22/ADMIN_USER_MANUAL.md` covering bulk import, JSON/ZIP media, edit/archive, RBAC, audit, and asset paths.

## Database
Flyway migration: `V22__question_source_year_and_staff_admin.sql`.
Never edit earlier applied migrations. Deploy backend and allow Flyway to apply V22 before using source/year fields.

## Important behavior
- Papers endpoint now requires `subjectId`; it no longer returns every subject's papers.
- Chapter listing remains keyed by the selected `paperId`; active chapter pickers omit archived chapters.
- Staff creation and role changes require `SUPER_ADMIN`. UI route checks supplement, but do not replace, backend authorization.
- Chapter-package `boardYears` support was already present in Phase 20/21; bookmark source/year rendering now uses it as a fallback.

## Verification status
Run the checks listed in `docs/phase22/ADMIN_USER_MANUAL.md` in the target environment. This patch does not claim production deployment or live-database verification.
