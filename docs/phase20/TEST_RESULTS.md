# Phase 20 verification results

Run date: 2026-12-06

| Check | Result | Detail |
|---|---|---|
| JSON Schema meta-validation | PASS | Draft 2020-12 schema accepted by Python `jsonschema` |
| Chemistry package schema validation | PASS | `chemistry-chapter-package.json` |
| Physics package schema validation | PASS | `physics-chapter-package.json` |
| Mathematics package schema validation | PASS | `mathematics-chapter-package.json` |
| ZIP manifest schema validation | PASS | `zip-manifest.example.json` and ZIP `manifest.json` |
| ZIP archive integrity | PASS | `ZipFile.testzip()` returned `None`; entries are `manifest.json` and `media/figure-01.png` |
| ZIP media integrity | PASS | PNG byte size and SHA-256 matched manifest |
| Flyway filename ordering | PASS | V20 is the highest numeric migration after V19 |
| V20 destructive SQL scan | PASS | No `DROP TABLE` or `DELETE FROM` statement found |
| Java parser-level syntax scan | PASS (limited) | `javac -proc:none` reported no parser-level syntax patterns; dependency resolution was unavailable, so this is not a compile result |
| Maven backend compile/tests | NOT RUN | `mvn: command not found` (exit 127) |
| PostgreSQL/Flyway integration | NOT RUN | No PostgreSQL client/server or Docker available in this environment |
| Admin dependency install | BLOCKED | `npm ci` timed out reaching the registry; `npm ci --offline` failed with `ENOTCACHED` for Vite |
| Admin typecheck/lint/build/Vitest | NOT RUN | Required npm dependencies could not be installed |
| Android Java/XML/build/regression | NOT RUN | No Android module was present in the uploaded archive |
| ZIP import against configured MediaStorage | NOT RUN | Requires a running backend, PostgreSQL and configured media provider |

**Interpretation:** The schema/sample/ZIP static checks passed. This patch has not received a full backend compile, database migration test, admin build, or end-to-end media import test. Do not treat the patch as production-verified until those checks pass in the project environment.
