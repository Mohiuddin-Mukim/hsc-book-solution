# Phase 21 — Catalog scope, textbook sequence, bilingual versions and Android math

## Scope and compatibility

This is an incremental patch against the supplied project. It keeps existing Question,
QuestionVersion, SolutionVersion, content-block and media entities. No existing question
IDs are recreated by the language-version flow. Flyway V21 adds per-language current and
published pointers while retaining the legacy `question.current_version_id`,
`question.published_version_id`, `solution.current_version_id`, and
`solution.published_version_id` columns as compatibility pointers.

## 1. Catalog scoping

The Admin Catalog page now invalidates dependent state and pending requests when Subject
or Paper changes. Paper and Chapter results are only accepted for the latest selected scope.
The chapter update endpoint rejects an unknown Paper ID. Chapters remain owned by `paper_id`;
there is no global chapter list query in the Chapter management workflow.

## 2. Block-wise student chapter sequence

`GET /api/v1/catalog/chapters/{chapterId}/content?language=bn` is the default Student
Chapter sequence. Student search now resolves the published version for the requested language
instead of relying exclusively on the Question's legacy single published pointer. Blocks and nested items are returned in `display_order, id` ascending
order. The Android chapter screen now shows the block list first; tapping a block shows its
questions and preserves the exact item `numberLabel`. The separate Practice mode retains
the existing type/difficulty/marks filters and paginated question list.

Admin Catalog question lifecycle and Student chapter screens now show blocks first, then
questions within the selected block. Admin Chapter Content Builder also accepts a block
`numberLabel` when manually creating or editing a block. Existing `display_order` and
drag/drop ordering remain independent of the label; labels are never rewritten when reordering.

## 3. Single-question bilingual authoring

1. Open an existing question in Question Editor.
2. Choose Bangla or English in the Language selector.
3. If that language exists, its version is loaded. If it does not exist, the editor opens an
   empty language draft.
4. Save draft. A missing language creates a new `QuestionVersion` under the same Question ID.
   It does not change the other language's version or published pointer.
5. Submit, approve, and publish that language from the language-specific workflow panel.

Existing published language content remains readable while a new language version is in review.
Published QuestionVersion records are immutable. Updating a version's language code is rejected;
a new language version must be created instead.

### Language endpoints

- `GET /api/v1/admin/authoring/questions/{questionId}/languages`
- `GET /api/v1/admin/authoring/language-review-queue?status=SUBMITTED`
- `GET /api/v1/admin/authoring/questions/{questionId}?language=bn|en`
- `POST /api/v1/admin/authoring/questions/{questionId}/versions/{versionId}/submit`
- `POST /api/v1/admin/authoring/questions/{questionId}/versions/{versionId}/review`
  - body targetStatus: `APPROVED` or `CHANGES_REQUESTED`
- `POST /api/v1/admin/authoring/questions/{questionId}/versions/{versionId}/publish`

Permissions are enforced server-side: CONTENT_READ, CONTENT_EDIT, CONTENT_REVIEW and
CONTENT_PUBLISH. Language workflow actions are audited.

## 4. Bulk bilingual package

In a schema 2.0 question object, `languageCode` + `stem` represent the primary language.
The optional `translations` array contains the other language version(s). Currently `bn`
and `en` are supported, so the array may contain at most one entry and may not repeat the
primary language. Each translation can include its own stem, marks, MCQ options, MCQ
explanation, CQ subparts, final answer, solution and media references.

Example:

```json
{
  "externalId": "chem-q01",
  "questionType": "CQ",
  "languageCode": "bn",
  "stem": "একটি নমুনায় আয়ন শনাক্ত করার পরীক্ষাটি ব্যাখ্যা কর।",
  "translations": [
    {
      "languageCode": "en",
      "stem": "Explain the test used to identify ions in a sample."
    }
  ]
}
```

Both language versions are imported under the same external question ID and Question UUID.
The package importer creates a QuestionVersion per language. ZIP media references inside
translations are resolved to that language's QuestionVersion/solution version.

## 5. Android scientific notation and LaTeX

The Android reader now:
- enables `$...$`, `\\(...\\)`, `$$...$$` and `\\[...\\]` MathJax delimiters;
- enables MathJax text commands and escape processing;
- renders common raw powers (`10^3`), subscripts (`H_2O`) and textbook parallel notation
  (`AB // CD`) when no explicit TeX delimiters are supplied;
- waits for MathJax typesetting before measuring the WebView height;
- uses the same math-aware rendering for MCQ option text.

Raw `//` is interpreted as the common geometry parallel notation only when it is between
short alphabetic labels (for example `AB // CD`). Other slash text is unchanged.

## 6. Migration and application

1. Back up PostgreSQL and the project.
2. Merge this patch by its relative paths.
3. Run the backend so Flyway applies `V21__multilingual_question_publication.sql`.
4. Confirm V21 succeeded before opening the Admin editor.
5. Test an existing English question by adding Bangla and verify both language states.
6. Test `docs/phase21/chemistry-bilingual-chapter-package.json` in package validation preview.
7. Test the same package in a disposable chapter before production import.
8. Install the Android app and verify `10^3`, `H_2O`, `$ \\text{g} $`, `AB // CD`, MCQ option math,
   and a normal text-only question.

## Known limits

- Only `bn` and `en` language codes are accepted by the new bilingual package flow.
- Existing single-language APIs and global workflow remain for compatibility. The new language
  workflow should be used for a translation added to an already-published question.
- The legacy flat catalog question-list API still uses its original global published pointer;
  the Android default chapter view uses the block content endpoint, which is language-aware.
- The supplied archive includes Android source, but a full Android build still depends on the
  Gradle wrapper distribution and Android SDK being available in the execution environment.


Exact environment check results are recorded in `TEST_RESULTS.md`.
