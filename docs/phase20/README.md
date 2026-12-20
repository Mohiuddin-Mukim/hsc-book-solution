# HSC Academic Solution — Phase 20 patch notes

## Scope and compatibility decision

This patch adds an additive block-based layer around the existing catalog and question lifecycle. `question`, `question_version`, `solution`, `solution_version`, `solution_step`, `mcq_option`, `mcq_explanation`, `question_media_attachment`, `solution_step_media_attachment`, and `media_asset` remain the canonical question/solution/media records. A `content_item` of type `QUESTION` references the existing `question.id`; it does not duplicate question content.

The existing Book → Paper → Chapter relationship is retained. A Book can be subject-wide or linked to a Paper using the existing `book.paper_id`; Chapter remains owned by Paper. BookEdition remains unchanged. Paper and Chapter cover-media references are added as nullable fields.

Existing schema 1.0 routes under `/api/v1/admin/imports` are untouched. Schema 2.0 has separate chapter-package routes. Existing public question endpoints, bookmarks, search, review history, payment/commerce, and authentication routes are not removed.

## Database migration

- `V20__hybrid_block_content_architecture.sql`

The migration adds:

- `content_block` and `content_item` with UUID primary keys, independent `display_order`, preserved `number_label`, JSONB metadata, status and archive support.
- `question_classification` for extensible subtype/custom values.
- `exam_board` and `question_board_year` for multiple board/year/session associations.
- `question_topic` for normalized optional topic associations.
- nullable Paper and Chapter cover references to the existing `media_asset` table.

The migration does not rewrite existing question IDs, version IDs, bookmarks, media attachments, editions, or import rows. It adds no destructive `DROP TABLE`/`DELETE` migration.

Nested item writes are constrained to the same block by a PostgreSQL trigger. Service validation additionally limits nesting to 12 levels and 5,000 items per package/block.

## Block and item semantics

Block types:

`STUDENTS_WORK`, `WORKED_EXAMPLE`, `THEORY_MCQ`, `EXERCISE`, `QUESTION_GROUP`, `TOPIC_GROUP`, `INSTRUCTION`, `PASSAGE`, `CUSTOM`.

Item types:

`GROUP`, `TOPIC`, `QUESTION`, `INSTRUCTION`, `PASSAGE`, `MEDIA`.

`number_label` is stored as entered and is never recomputed during reordering. `display_order` is independent. A QUESTION item must reference a question in the same chapter as its block. A published block is shown in the default student chapter sequence; question nodes only render the published QuestionVersion.

Block workflow:

1. DRAFT → SUBMITTED (`CONTENT_EDIT`)
2. SUBMITTED → APPROVED or CHANGES_REQUESTED (`CONTENT_REVIEW`)
3. APPROVED → PUBLISHED (`CONTENT_PUBLISH`)
4. Archive is non-destructive (`CONTENT_EDIT`)

Publishing a block requires every referenced question to have a published status and a current version. It promotes current versions to the published pointers for questions in that block. The existing database triggers continue to protect previously published versions from mutation.

## Question classification and metadata

The existing `question.question_type` values remain unchanged: `MCQ`, `CQ`, `SHORT`, `NUMERICAL`, `OTHER`.

Subtype and custom classification values are rows in `question_classification` and are also retained in QuestionVersion metadata for client compatibility. Admins can add new values without changing a PostgreSQL enum. CQ subparts are stored as structured JSON in QuestionVersion metadata, not concatenated into the stem. Board/year/session values are normalized in `question_board_year`. Optional topic links use `question_topic`.

## JSON Schema 2.0

Schema file:

`src/main/resources/package-schema/hsc-chapter-package-2.0.schema.json`

The root `packageType` is `HSC_CHAPTER_PACKAGE`. A Question is a `QUESTION` item whose `question` property carries the question payload. A Question payload supports main type, subtype, marks, stem, MCQ options/explanation, CQ subparts, situation reference, board/year/session, topic code, media references, tags/classifications, solution summary/steps/final answer and metadata.

Every block in a 2.0 package requires a stable `externalId`. Question external IDs are required. IDs are external references only; database primary keys remain generated UUIDs.

Sample packages:

- `chemistry-chapter-package.json`
- `physics-chapter-package.json`
- `mathematics-chapter-package.json`

ZIP sample:

- `chapter-package-media-example.zip`
- `zip-manifest.example.json`

## ZIP media package

ZIP root layout:

```text
chapter-package.zip
├── manifest.json
└── media/
    └── figure-01.png
```

`manifest.json` contains the complete JSON 2.0 package and a `mediaManifest` array. Each media entry has an `externalId`, relative `path`, allowed `mimeType`, SHA-256, optional size, caption, alt text, role and placement.

The ZIP importer validates before writing content:

- compressed upload ≤ 30 MB;
- ≤ 250 entries;
- ≤ 15 MB per uncompressed entry;
- ≤ 100 MB total uncompressed data;
- relative paths only; rejects absolute paths, drive prefixes, backslashes and `..`/`.` segments;
- duplicate normalized paths and duplicate filenames rejected;
- JPEG, PNG and WebP only, with MIME signature checked against manifest;
- SHA-256 and optional byte size checked;
- missing referenced files rejected;
- unreferenced ZIP files rejected;
- media manifest references and unused media are reported during validation.

Media bytes are uploaded through the existing `MediaService` and media storage router; no client filesystem path is accepted and JSON does not contain Base64 images. Question and solution-step attachments reuse the existing attachment tables. `role`, caption, alt text and placement are retained; placement is stored in version/step JSON metadata.

## Import atomicity and idempotency

JSON 2.0 import is a single database transaction. A validation or commit failure rolls back the package rows and question/version rows rather than leaving a partially committed chapter. `idempotencyKey` is stored in the existing `idempotency_record` table and a different payload with the same key returns HTTP 409.

Modes:

- `CREATE_ONLY`: existing question external IDs are rejected.
- `UPDATE_AS_NEW_VERSION`: a new QuestionVersion and SolutionVersion are created for an existing same-chapter question; existing published version pointers are preserved until the approved block is published.
- `SKIP_DUPLICATES`: an existing block external ID skips that block; otherwise existing question IDs are linked without creating another question version.

`UPDATE_AS_NEW_VERSION` keeps the Question external ID but requires a new block external ID for a new block revision. Existing block external IDs are unique within a chapter and are not overwritten in place.

The existing schema 1.0 bulk importer retains its current per-row retry/partial behavior. Schema 2.0 currently uses package-level atomicity rather than per-item retry; retry the same payload with the same idempotency key after correcting the failure, or use a new key for a changed package.

## API endpoints added

### Admin chapter builder

- `GET /api/v1/admin/chapters/{chapterId}/content`
- `POST /api/v1/admin/chapters/{chapterId}/blocks`
- `PUT /api/v1/admin/chapters/blocks/{blockId}`
- `POST /api/v1/admin/chapters/blocks/{blockId}/items`
- `PUT /api/v1/admin/chapters/{chapterId}/blocks/order`
- `PUT /api/v1/admin/chapters/blocks/{blockId}/items/order`
- `POST /api/v1/admin/chapters/blocks/{blockId}/submit`
- `POST /api/v1/admin/chapters/blocks/{blockId}/review`
- `POST /api/v1/admin/chapters/blocks/{blockId}/publish`
- `POST /api/v1/admin/chapters/blocks/{blockId}/archive`
- `POST /api/v1/admin/chapters/{chapterId}/packages/validate`
- `POST /api/v1/admin/chapters/{chapterId}/packages/import`
- `POST /api/v1/admin/chapters/{chapterId}/packages/zip/validate`
- `POST /api/v1/admin/chapters/{chapterId}/packages/zip`

### Student chapter sequence and practice

- `GET /api/v1/catalog/chapters/{chapterId}/content?language=bn`
- `GET /api/v1/catalog/chapters/{chapterId}/practice?questionType=MCQ&classification=UNIVERSITY&boardCode=DHAKA&year=2024&language=bn`

Both routes use the existing `ContentAccessService`. The content route returns `sequenceMode: BOOK_SEQUENCE`, ordered blocks/items, original number labels, published question content, MCQ options, CQ subparts, board/year tags, media, and published solution content. Practice is a separate filtered response and does not replace the default book sequence.

### Catalog cover uploads

- `POST /api/v1/admin/catalog/manage/papers/{id}/cover`
- `POST /api/v1/admin/catalog/manage/chapters/{id}/cover`

The existing Book cover endpoint remains unchanged.

## Android integration contract

The uploaded archive contains no Android module, so no Java/XML Android source was changed. The intended Android integration is:

1. Keep existing Book/Paper/Chapter navigation and entitlement checks.
2. For the default chapter page, call `/api/v1/catalog/chapters/{chapterId}/content?language={bn|en}`.
3. Render `blocks` and `items` in the returned order; use `numberLabel` verbatim. Render QUESTION nodes from the nested `question` payload.
4. Keep the existing `/api/v1/catalog/chapters/{chapterId}/questions` and `/api/v1/catalog/questions/{id}` flows as backward-compatible fallback/detail routes.
5. Use `/practice` for type/subtype/board/year filtering; do not group the default chapter view by type.
6. Offline manifest generation now adds an optional (`required=false`) `CHAPTER_CONTENT` JSON resource whose download URL is the chapter content endpoint. Existing QUESTION and MEDIA manifest items remain present. New Android clients should recognize and cache this resource as part of the selected chapter package; block-level MEDIA nodes and chapter/paper covers are also added as MEDIA manifest resources. Legacy clients can continue using the existing QUESTION and MEDIA resources while ignoring the unknown optional type.

## Setup

1. Back up PostgreSQL and the existing media storage before applying the patch.
2. Apply the patch files over the matching project root; do not replace the full project.
3. Run the backend with its normal profile/configuration. Flyway should apply V20 after V19 on startup.
4. Verify the Flyway history row for V20 and confirm the new tables/cover columns exist.
5. Start Admin using the existing `.env` and commands. The builder is available from Catalog Management → chapter → Open Content Builder.
6. Select a chapter, validate a sample JSON package, inspect validation paths, then import a small test package in a non-production database.
7. For media, use the supplied ZIP example and verify the media asset appears in the existing Media Library.
8. Publish each new question through the existing question review/publish workflow, then submit/approve/publish its containing block.
9. Verify the student content endpoint and the chapter offline manifest before deploying.

## Known limitations / explicit test boundary

- No Android source was present in `combine.zip`; Android rendering, Java compilation and navigation regression could not be run or patched.
- The environment did not contain Maven. Backend compilation, unit tests and Flyway execution were not run.
- `npm ci` timed out while reaching the npm registry; offline installation also failed because Vite was not cached. Admin typecheck/build/lint/Vitest could not be completed. A global `tsc` invocation was attempted but React/Vite/Vitest dependencies and type declarations were absent, so its errors are dependency-resolution errors and not a passing typecheck.
- The JSON Schema and three sample JSON packages were validated locally with Python `jsonschema` (pass). ZIP structure and checksums were generated and inspected locally; the Java ZIP import path still needs an integration test against PostgreSQL and the configured media backend.
- ZIP media upload uses the existing storage abstraction inside the package transaction. If an external object-store write succeeds and a later database/attachment operation fails, the external object may need orphan cleanup. Test this failure path with the configured storage provider before production use.
- Schema 2.0 package import is atomic at package level; per-item retry is not yet implemented. The legacy 1.0 importer retains its existing retry support.
- The Builder currently supports block editing, archive, drag ordering and root-item insertion/linking. Rich inline editing/duplication of every nested item is not complete; use JSON 2.0 for complex nested structures and multi-question authoring.
- `UPDATE_AS_NEW_VERSION` is safest when a package creates a new block external ID for a revision while reusing the existing question external ID. Existing block external IDs are unique within a chapter; package-level block replacement/merge is not a destructive overwrite operation.
