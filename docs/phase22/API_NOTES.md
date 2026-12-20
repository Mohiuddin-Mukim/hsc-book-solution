# Phase 22 — API notes

Most existing routes are reused. One draft-only classification update endpoint was added; some existing response DTOs now expose additional fields.

## Content Library

`GET /api/v1/admin/catalog/questions?chapterId={id}&publishedOnly=false&page={page}&size=100`

The existing question summary now also returns:
- `languageCode`
- `stemPreview` (bounded preview text)
- `marks`
- `versionNo`
- `hasSolution`

The Admin client follows `totalPages` so chapters with more than 100 questions are fully listed.

## Question editor

Existing routes used:
- `GET /api/v1/admin/authoring/questions/{questionId}?language=bn|en`
- `GET /api/v1/admin/authoring/questions/{questionId}/languages`
- `GET /api/v1/admin/authoring/questions/{questionId}/history`
- `PUT /api/v1/admin/authoring/questions/{questionId}/versions/{versionId}`
- `POST /api/v1/admin/catalog/questions/{questionId}/versions`
- `POST /api/v1/admin/catalog/questions/{questionId}/versions/{versionId}/mcq-options`
- `POST /api/v1/admin/catalog/questions/{questionId}/versions/{versionId}/mcq-explanation`
- `POST /api/v1/admin/catalog/questions/{questionId}/solution/versions`
- `PUT /api/v1/admin/authoring/questions/{questionId}/solution/versions/{versionId}`
- `POST /api/v1/admin/authoring/questions/{questionId}/rollback`

The question detail response now includes `publishedVersionId`; solution detail includes its `publishedVersionId`. Question-version detail includes `finalAnswer`.

The create/update solution payload accepts optional `finalAnswer`. Existing payloads remain compatible.

## Safe archive

Existing routes:
- `DELETE /api/v1/admin/catalog/manage/questions/{questionId}` — archive
- `POST /api/v1/admin/catalog/manage/questions/{questionId}/restore` — restore

These endpoints retain the existing `PERM_CONTENT_REVIEW` authorization and audit behavior. No hard-delete endpoint was introduced.

## Draft classification

`PUT /api/v1/admin/catalog/manage/questions/{questionId}/classification`

Updates `questionType` and `difficulty` for a non-published, non-archived question. Published/archived questions are rejected with HTTP 409 so practice/search classification cannot change underneath published content.
