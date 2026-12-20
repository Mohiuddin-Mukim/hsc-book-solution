# Phase 22 — Patch Manifest

Base archive: `combine(2).zip`

The ZIP contains only the following changed and new files, stored relative to the `combine/` project root.

## Updated files

- `admin/src/api/authoring.ts`
- `admin/src/api/authoringContracts.ts`
- `admin/src/api/catalog.ts`
- `admin/src/pages/ContentLibraryPage.tsx`
- `admin/src/pages/QuestionEditorPage.tsx`
- `admin/src/style.css`
- `android/app/src/main/java/bd/hscsolution/student/ui/BookmarksFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/SafeMathWebView.java`
- `android/app/src/main/res/layout/item_bookmark.xml`
- `android/app/src/test/java/bd/hscsolution/student/ReaderHtmlTest.java`
- `backend/src/main/java/bd/hscsolution/catalog/controller/AdminCatalogManagementController.java`
- `backend/src/main/java/bd/hscsolution/catalog/dto/AcademicDtos.java`
- `backend/src/main/java/bd/hscsolution/catalog/dto/AuthoringDtos.java`
- `backend/src/main/java/bd/hscsolution/catalog/service/AcademicCatalogService.java`
- `backend/src/main/java/bd/hscsolution/catalog/service/AuthoringService.java`
- `backend/src/main/java/bd/hscsolution/student/BookmarkService.java`

## New files

- `android/scripts/install-mathjax-assets.ps1`
- `docs/phase22/API_NOTES.md`
- `docs/phase22/README.md`
- `docs/phase22/TEST_RESULTS.md`

## Not included
- No generated build output (`dist`, `build`, `target`, `.gradle`, `node_modules`).
- No database migration.
- The MathJax distribution itself is not embedded because network access was unavailable during patch creation. Run `android/scripts/install-mathjax-assets.ps1` once to install the pinned official browser assets.
