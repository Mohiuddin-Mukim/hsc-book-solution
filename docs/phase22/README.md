# Phase 22 — Content Library Editing & Bookmark Math Preview

This patch is based only on the supplied `combine(2).zip` project.

## Scope

### Admin content library and editor
- Content Library now identifies each question using a readable statement preview, type, status, version, language, marks, and solution availability.
- Question listing loads every page returned by the chapter questions endpoint instead of silently stopping at the first 100.
- Each question opens the editor in the language of the selected version. English and Bangla shortcuts are also available.
- The editor selects an available language automatically when no language was explicitly requested.
- When a requested translation does not exist, the existing version is shown as a read-only reference; the new language editor remains separate.
- Published question and solution versions are treated as immutable. Saving creates a new draft version.
- A same-language question draft copies its previous MCQ options, explanations, and question media.
- A same-language solution draft copies its previous solution steps and step media. The editor can change, add, remove, and reorder steps before saving.
- MCQ option and explanation saves replace the saved set for the draft version instead of appending duplicate options/explanations.
- Question and solution final-answer metadata is returned to the editor and can be updated without clearing it accidentally.
- Draft question type/difficulty edits are persisted. Published and archived classifications remain locked until an approved content transition.
- Version history is visible. Restoring a historical question version creates a new draft; it does not overwrite the historical row.
- Question removal is a reversible archive action. The existing server-side permission and audit behavior is retained.

### Android Smart Bookmarks
- Bookmark question previews are limited to four lines.
- Plain text uses a native TextView. Only mathematical/scientific content creates a MathJax WebView, reducing WebView work for ordinary questions.
- Math previews use the same ReaderHtml normalization and local MathJax assets as the question reader, including `$...$`, `$$...$$`, `\(...\)`, powers, subscripts, and supported geometry notation.
- Bookmark cards use tighter spacing and note previews are limited to two lines.

## Database / Flyway

No Flyway migration is required. The patch uses the existing version, language-state, MCQ, media attachment, solution-step, and bookmark tables present in the supplied project.

## Apply safely

1. Back up the project and database.
2. Extract this patch into the project root, preserving the relative paths. Overwrite only the files included in this ZIP.
3. Run the backend build and tests in the project's normal Maven environment.
4. Apply no manual SQL; there is no new migration.
5. Run the Admin typecheck, lint, tests, and production build after installing the lockfile dependencies.
6. Before building Android, run from PowerShell:
   `powershell -ExecutionPolicy Bypass -File .\\scripts\\install-mathjax-assets.ps1` (run from the `android` directory, or pass the full script path).
   This requires Node.js/npm and internet access once. It copies the full MathJax browser component set into `android/app/src/main/assets/mathjax`, which is also required by the existing offline package worker.
7. Build the Android app with the repository Gradle wrapper.
8. In a local/staging environment, test:
   - a legacy published question with no language-state row;
   - an English-only question opened from Content Library;
   - editing a published MCQ and confirming options/media are copied into a new draft;
   - saving MCQ options twice and confirming there are no duplicates;
   - editing a published solution and confirming steps/media are copied;
   - archive and restore permissions;
   - bookmarks containing `$...$`, `$$...$$`, `x^2`, `H_2O`, and `AB // CD`.

Do not deploy directly to production before these checks pass.

If MathJax asset installation is skipped, formulas will not render offline and the existing offline manifest worker will fail its bundled renderer check. This is an explicit prerequisite, not a verified success in this environment.

## Important behavior

- Archive is soft deletion. It does not physically delete question versions, bookmarks, solutions, media, or review history.
- Published question/solution versions remain immutable.
- Historical restore creates a new draft version.
- A translation is a separate language version under the same Question ID. It does not overwrite the source-language text.
