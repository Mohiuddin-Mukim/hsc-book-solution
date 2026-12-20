# Phase 18 — Catalog Operations, Payment Analytics and Book Covers

## What changed

### Admin content operations
- Added `/catalog-management` workspace for book, chapter and question lifecycle operations.
- Book and chapter edits use PUT endpoints; archive operations are soft archive (`is_active=false`) rather than hard DELETE, preserving foreign keys, orders, entitlements, bookmarks and audit history.
- Restore endpoints are available for archived books/chapters/questions.
- Question edit remains in the existing Question Editor; review state transitions and reviewer comments remain in Review Queue.
- Every new update/archive/restore/cover action writes an audit record.
- Book cover upload uses the existing media validation/quarantine/storage pipeline and stores only `cover_media_asset_id` in the book row. Books can optionally be linked to a specific paper (1st/2nd paper); the Android book action prompts the student to choose a paper and fetches only books linked to it. Subject-wide books remain supported.

### Book cover delivery
- Public catalog book payload now includes `paperId` and `coverMediaAssetId` (both nullable for legacy books). `GET /catalog/subjects/{subjectId}/books?paperId=...` filters to a selected paper.
- Public media delivery authorizes a media asset when it is referenced as a book cover.
- Android book cards show a compact cover thumbnail; missing covers use a neutral placeholder.
- Book downloads now emit the same DOWNLOAD_COMPLETED / DOWNLOAD_FAILED analytics events as chapter downloads.

### Analytics diagnosis and fix
- Previous Payment outcomes depended on `PAYMENT_OUTCOME` rows in the product analytics event stream. The commerce lifecycle did not consistently emit those client events, so the panel could legitimately be empty even when payments existed.
- Payment outcomes now query `customer_order` and `manual_payment_request` directly, so old and new gateway/manual transactions are included.
- Added `/api/v1/analytics/admin/financial` for totals, paying users, successful/pending/failed orders, revenue by plan, payment method and daily revenue.
- Revenue fields are stored in minor currency units; the admin UI converts BDT minor units (paisa) to BDT for display.
- Downloads represent client-reported completed/failed offline book/chapter downloads. Import quality represents server-recorded `IMPORT_OUTCOME` stages/statuses and success/error row counts. Subscription funnel remains event-based.

## New migration
- `V19__catalog_management_book_covers_and_financial_analytics.sql`
- Adds nullable `book.paper_id` and `book.cover_media_asset_id`, and `is_active` flags to book/chapter/topic.
- No prior migrations were edited; V18 and all earlier migrations remain intact.

## New/updated endpoints
- `PUT /api/v1/admin/catalog/manage/books/{id}`
- `POST /api/v1/admin/catalog/manage/books/{id}/cover` (multipart field `file`)
- `DELETE /api/v1/admin/catalog/manage/books/{id}` (soft archive)
- `POST /api/v1/admin/catalog/manage/books/{id}/restore`
- `PUT /api/v1/admin/catalog/manage/chapters/{id}`
- `DELETE /api/v1/admin/catalog/manage/chapters/{id}` (soft archive)
- `POST /api/v1/admin/catalog/manage/chapters/{id}/restore`
- `DELETE /api/v1/admin/catalog/manage/questions/{id}` (archive)
- `POST /api/v1/admin/catalog/manage/questions/{id}/restore` (returns to DRAFT)
- `GET /api/v1/analytics/admin/financial?from=YYYY-MM-DD&to=YYYY-MM-DD`

## Operational notes
- Admin must have `CONTENT_EDIT` to edit/archive books and chapters; `CONTENT_REVIEW` to archive/restore questions; `MEDIA_MANAGE` to upload covers; `ANALYTICS_READ` to view financial analytics.
- Soft archive is deliberate: books/chapters may be referenced by historical orders, subscriptions, packages and student progress. Do not replace these operations with SQL hard deletes.
- The existing MediaValidationService accepts only validated JPEG/PNG/WebP images within configured size/dimension limits.
- Existing books have no cover until an admin uploads one; the Android placeholder is expected for those rows.
