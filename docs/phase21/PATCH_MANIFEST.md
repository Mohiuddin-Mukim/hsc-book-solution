# Phase 21 Patch Manifest

Base: `combine(1).zip` supplied for this request  
Patch contents: changed/new files only; paths are relative to `HSC_Academic_Solution_Phase_1/`.

- Changed existing files: 23
- New files: 8
- Total project files in patch: 31
- Flyway migration: `backend/src/main/resources/db/migration/V21__multilingual_question_publication.sql`

## Changed files

- `admin/public/schemas/hsc-chapter-package-2.0.schema.json`
- `admin/src/api/authoring.ts`
- `admin/src/pages/CatalogManagementPage.tsx`
- `admin/src/pages/ChapterContentBuilderPage.tsx`
- `admin/src/pages/QuestionEditorPage.tsx`
- `admin/src/pages/ReviewQueuePage.tsx`
- `android/app/src/main/java/bd/hscsolution/student/content/ContentApi.java`
- `android/app/src/main/java/bd/hscsolution/student/content/ContentRepository.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/QuestionAdapter.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/QuestionDetailFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/QuestionListFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/ReaderHtml.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/SafeMathWebView.java`
- `android/app/src/main/res/layout/fragment_question_list.xml`
- `backend/src/main/java/bd/hscsolution/catalog/controller/AdminAuthoringController.java`
- `backend/src/main/java/bd/hscsolution/catalog/controller/AdminCatalogManagementController.java`
- `backend/src/main/java/bd/hscsolution/catalog/repository/QuestionSearchRepository.java`
- `backend/src/main/java/bd/hscsolution/catalog/service/AcademicCatalogService.java`
- `backend/src/main/java/bd/hscsolution/catalog/service/AuthoringService.java`
- `backend/src/main/java/bd/hscsolution/content/BlockContentService.java`
- `backend/src/main/java/bd/hscsolution/content/StudentChapterContentService.java`
- `backend/src/main/resources/package-schema/hsc-chapter-package-2.0.schema.json`
- `backend/src/test/java/bd/hscsolution/content/BlockContentPackageValidationTest.java`

## New files

- `admin/public/templates/chemistry-bilingual-chapter-package.json`
- `android/app/src/main/java/bd/hscsolution/student/ui/ChapterBlockAdapter.java`
- `backend/src/main/resources/db/migration/V21__multilingual_question_publication.sql`
- `backend/src/test/resources/phase21/chemistry-bilingual-chapter-package.json`
- `docs/phase21/PATCH_MANIFEST.md`
- `docs/phase21/PHASE21_FIX_README.md`
- `docs/phase21/TEST_RESULTS.md`
- `docs/phase21/chemistry-bilingual-chapter-package.json`
