# Phase 23 Test Results

## Checks completed in this environment

- Parsed all 101 Android XML resource files with Python XML parser: **PASS, 0 malformed XML files**.
- Checked `strings.xml` for duplicate string resource names: **PASS, 0 duplicates**.
- Compiled the standalone `UserFacingError`, `ApiError`, and `ApiException` Java classes with `javac`: **PASS**.
- Ran a Java smoke harness for `UnknownHostException`, `ConnectException`, `SocketTimeoutException`, and HTTP 500 mapping: **PASS**; messages were human-readable and did not expose the sample SQL exception.
- Parsed all changed Java source files with `javac` syntax diagnostics enabled: **0 syntax-like diagnostics**. Full compilation was blocked by unavailable Android/Spring/Retrofit dependencies in the bare environment.
- Attempted `bash android/gradlew --offline :app:compileDebugJavaWithJavac`: **BLOCKED** because Gradle 8.13 was not cached and the environment could not resolve `services.gradle.org`.
- Maven executable/wrapper dependencies were unavailable in the environment: backend Maven build and tests **NOT RUN**.
- PostgreSQL/Flyway migration and entitlement integration tests: **NOT RUN**; V23/V24 migrations and entitlement SQL were reviewed statically only.
- Android emulator/device navigation, theme, dialogs, and offline expiry/re-purchase flow: **NOT RUN**.
- MathJax installer: **NOT RUN** because network access was unavailable; the source archive's `android/app/src/main/assets/mathjax/` directory is empty.

## Required verification on the developer machine

1. Run backend tests and start the backend so Flyway applies V23.
2. Confirm `OFFLINE_ENFORCE_ENTITLEMENT=true` in the backend environment.
3. Run Android unit tests and assemble the debug app.
4. Test block search by block number/title and by a word that occurs inside a nested question stem.
5. Test question search by a number label such as `1.2(a)` and by a word from the question stem.
6. Open a block, open a question, press Back; verify the question list inside the same block is restored. Press Back again; verify the block list. Press Back once more; verify the chapter list.
7. Publish English question + English solution, then add/publish a Bengali version. Verify the English reader still receives the English published solution, and a Bengali draft is not exposed before publication.
8. Toggle theme on Home, open Profile, and verify the same selection remains. Repeat with light, dark and system modes.
9. Download a paid chapter, expire the entitlement, and verify the package remains stored but cannot open. Confirm the expiry dialog links to Plans. Renew the plan, refresh access, and verify the package unlocks without re-downloading unchanged question/media assets.
10. Sign in with a different account on the same device; verify the previous account's package remains locked until a matching entitlement is purchased and a new user-scoped manifest is fetched.
11. Install the MathJax assets before testing offline formula rendering and offline package integrity.
