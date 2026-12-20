# Phase 22 — Test results

Validation performed against the extracted `combine(2).zip` project.

| Check | Result | Details |
|---|---|---|
| TypeScript/TSX syntax transpilation | PASS | All 5 changed TS/TSX/API files transpiled with zero syntax diagnostics. |
| Full Admin TypeScript typecheck | NOT RUN / BLOCKED | The archive has no `admin/node_modules`; React, React Router, KaTeX, Vite client typings and JSX runtime packages are not installed. A direct `tsc` attempt reported missing dependencies. No remaining feature-specific type diagnostics were reported after fixing the DTO types. |
| Admin lint / unit tests / production build | NOT RUN | Dependencies are not installed in this environment. |
| Android XML parsing | PASS | 112 Android XML files parsed; zero malformed XML files. |
| ReaderHtml Java compile | PASS | Compiled the real ReaderHtml source against a minimal Android Log stub. |
| ReaderHtml formula smoke test | PASS | `$\\text{g}$`, `v^2 + H_2O`, and `AB // CD` produced MathJax-delimited output. |
| SafeMathWebView Java syntax compile | PASS | Compiled the real SafeMathWebView and ReaderHtml source against minimal Android API stubs. This is not an Android Gradle build. |
| MathJax asset installation | NOT RUN / BLOCKED | The supplied archive contains an empty `android/app/src/main/assets/mathjax` folder. The installer is included, but this environment has no DNS/network access to fetch the official npm package. |
| Android Gradle compile / device test | NOT RUN | No Gradle distribution is cached in `~/.gradle/wrapper/dists`; no Android SDK/device runtime was validated. |
| Backend Java full compile / Maven tests | NOT RUN | Maven is not installed and Maven dependencies are not cached. A javac parse attempt was blocked by missing Spring/Jakarta/JPA dependencies; no Java syntax-pattern diagnostics were emitted. |
| PostgreSQL integration / transaction tests | NOT RUN | No database service was available. |
| Flyway | NOT APPLICABLE | No migration was added. |

## Formula smoke-test output

```text
$\\text{g}$
\\(v^{2}\\) + \\(H_{2}\\)O
\\(AB \\parallel CD\\)
```

## Required staging verification

The following checks still need to run in the normal project environment:
- `mvn clean verify`
- `npm ci`
- `npm run typecheck`
- `npm run lint`
- `npm run test`
- `npm run build`
- Run `scripts/install-mathjax-assets.ps1` from the `android` directory.
- `gradlew :app:compileDebugJavaWithJavac`
- PostgreSQL integration tests and manual review/publish workflow tests
