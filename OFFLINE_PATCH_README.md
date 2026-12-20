# Offline-first patch

Apply this ZIP over the `HSC_Academic_Solution_Phase_1` project root.

Includes only changed/new source files:
- Android Room navigation cache + migration 9 -> 10
- Catalog list and sanitized chapter-index cache fallback
- Explicit offline question detail gate (full detail remains manifest-download-only)
- WorkManager immediate + periodic analytics upload and durable retry behavior
- Backend migration V25, expanded event ingestion metadata and admin event query endpoint
- Admin analytics raw event filters and offline/online sync visibility
- Bengali architecture, rollout and smoke-test guide

Backend migration V25 is applied by Flyway at deployment. Android Room database migrates automatically from version 9 to 10.

Important: WorkManager can sync while the app is closed after connectivity returns, subject to Android OS background limits. Android force-stop prevents scheduled work until the app is launched again.

Validation performed and limitations are listed in the delivery message. Do not interpret source checks as a live production integration test.
