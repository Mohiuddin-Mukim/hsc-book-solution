# Phase 17 — Advanced Admin Controls, Smart Bookmarks & Student Profile

## Included
- V18 migration: profile fields, avatar storage metadata, bookmark notes, feature flags, system settings, rate-limit config and error log.
- Admin System Control: RBAC/permissions matrix, dynamic feature flags, maintenance mode, live health, DB latency, active-user estimate, API response metrics, server errors and audit history.
- Dynamic global API rate limit with database-configured requests/window.
- Server-side protection: ADMIN cannot assign SUPER_ADMIN roles; SUPER_ADMIN controls role permissions.
- Smart bookmarks: detailed list, search, question-type filter, tag filter, personal notes and direct solution navigation.
- Student profile: personal information, avatar upload, password change, security/device summary, active plan, recent bookmarks and transaction history.
- Home page cleaned: transaction/device shortcuts moved behind the profile hub.

## Important behavior
- Free/Paid is entitlement/subscription state, not an elevated security role. Administrative roles remain separate from student access.
- Maintenance mode leaves `/api/v1/admin/**` available so an administrator can turn maintenance off.
- Profile avatar bytes are stored through the existing media storage router, not PostgreSQL.
- Transaction status in the profile derives `EXPIRED` when an approved manual payment no longer has an active subscription.

## Migration
Apply Flyway V18 after V17. Do not edit previous migrations.

## Validation limitation
Source-level inspection and ZIP integrity can be checked in the patch environment. Full Maven/Gradle builds require the project's configured dependencies and Gradle distribution to be available locally; the sandbox cannot download the Gradle 8.13 distribution when it is absent.
