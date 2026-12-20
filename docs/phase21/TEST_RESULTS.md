# Phase 21 Fix Patch — Test Results

Date: 2026-12-08

## Passed checks

| Check | Result | Details |
|---|---|---|
| Java source parsing | PASS | JDK compiler parser accepted all 16 modified/new Java source files; `PARSE_ERRORS=0`. This is syntax parsing, not dependency-aware compilation. |
| TypeScript/TSX parsing | PASS | TypeScript compiler parser accepted all 5 changed TS/TSX files; `TYPESCRIPT_PARSE_ERRORS=0`. |
| Android XML parsing | PASS | All 97 XML resource files parsed successfully with an XML parser. |
| JSON Schema 2.0 | PASS | Backend and Admin schema copies are identical. Chemistry, Physics, Mathematics and bilingual Chemistry samples validate. |
| Reader math normalization | PASS | Executed `ReaderHtml` in a standalone JDK harness. `10^3`, `H_2O`, `$ \\text{g} $`, raw `\\text{g}`, `AB // CD`, and mixed text + math were recognized/rendered into expected TeX delimiters. |
| Flyway static ordering | PASS | Existing migrations are V1–V20; new migration is V21 and is the only V21 migration. |
| Patch source comparison | PASS | Patch contains only changed/new project-relative files; no unrelated project replacement. |
| ZIP integrity | PASS | Final patch ZIP CRC/integrity verification completed successfully. |
| Secret scan | PASS | No environment files, private keys, access tokens, or credential files are included in the patch. |

## Not run / blocked by environment

| Check | Result | Reason |
|---|---|---|
| Maven `clean verify` | NOT RUN | Maven executable and Maven wrapper are not available in the execution environment. |
| PostgreSQL migration/integration tests | NOT RUN | No PostgreSQL server/client is available. V21 was statically inspected but not executed against a database. |
| Admin `npm ci` / typecheck / build / lint / Vitest | BLOCKED | `npm ci` timed out while accessing the registry; offline install failed because Vite was not cached. Global TypeScript parser checks passed, but this is not a full typecheck/build. |
| Android Gradle compile | BLOCKED | Gradle wrapper attempted to download Gradle 8.13; DNS/network access to `services.gradle.org` failed. Java syntax parsing and XML parsing passed, but Android compilation was not completed. |
| Android runtime/UI verification | NOT RUN | No emulator/device runtime is available. |
| Full bilingual database workflow | NOT RUN | Requires V21 applied to a real PostgreSQL database and configured Admin/Student services. |

## Required local verification

Run these commands in the project environment after merging the patch:

```bash
# Backend
cd backend
mvn clean verify

# Admin
cd ../admin
npm ci
npm run typecheck
npm run lint
npm run test
npm run build

# Android (Windows)
cd ../android
gradlew.bat :app:compileDebugJavaWithJavac
```

Then test V21 on a disposable PostgreSQL database, add a second language to an existing question, submit/review/publish it, and verify both language versions in Student chapter view, search, question detail and offline download.
