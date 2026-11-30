# Phase 15 Patch

Apply this patch on the project that has passed Phase 14.

Important migration sequence:
V1 ... V13 -> V14 -> V15

Do not replace V14. Do not rerun earlier migrations.

The patch intentionally contains only new/updated files. It does not include `.git`, node_modules, build output or the complete project.

Phase 15 adds:
- privacy-conscious batched Android analytics
- idempotent event ingestion
- Room queue + WorkManager uploader
- daily aggregates and retention
- server-side import/payment/subscription events
- role-protected admin analytics dashboard
