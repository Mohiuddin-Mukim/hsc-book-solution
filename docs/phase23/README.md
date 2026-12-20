# Phase 23 — Student UX, Search, Navigation, Errors and Offline Entitlement

This is an incremental patch for the project root. It contains only changed and newly created files.

## Included fixes

1. **Inline search on the content/question screen**
   - A compact search icon stays at the top-right.
   - Tapping it reveals the search field; tapping it again closes and clears the field.
   - The block list searches block number/title/type and nested question number, title, and full question stem.
   - A block's question list searches question number, ID/type and the full stem.
   - Practice mode uses the server search endpoint; the backend now matches content-item number labels as well as question text and returns a bounded stem preview.

2. **Question cards and block titles**
   - Question cards display `Qn:- <number>` and a two-line question preview.
   - A repeated leading block number/title is stripped from the title, while the compact number badge remains visible.

3. **Language-specific published solutions**
   - A published solution in one language is resolved from that language's publication state.
   - A legacy published pointer is used only when its language matches the question.
   - A draft `currentVersionId` is never exposed to the public reader as a published solution.
   - The question detail ETag now includes the solution version so a solution update cannot be hidden by a stale question-only cache key.

4. **Meaningful error dialogs**
   - Added a shared error-message mapper for DNS, connection refusal, timeouts, TLS, HTTP 4xx/5xx and generic I/O failures.
   - Student-facing load/action failures across the main content, auth, profile, search, bookmark, device, payment and offline screens use a consistent dialog, with retry where appropriate.
   - Worker retry exhaustion now returns a user-readable network error instead of an empty WorkManager failure.

5. **Correct back navigation**
   - The currently opened block is saved and restored when a question detail screen is opened and closed.
   - Back from a question detail returns to the question list inside the same block.
   - Back from that question list returns to the block list; back from the block list returns to the chapter list.

6. **Persistent, less jarring theme switching**
   - Theme choice is synchronously persisted in application preferences before AppCompat recreates the activity.
   - Home's quick toggle and Profile's theme selector share the same preference source.
   - The activity/splash window background now resolves from the current light/dark surface color instead of flashing a fixed dark-blue background.

7. **Per-user offline entitlement expiry**
   - Offline manifest rows are now scoped to the authenticated user; one user's subscription end date can no longer overwrite another user's manifest.
   - `accessUntil` is the actual entitlement end time; no additional grace period is applied.
   - Entitlement enforcement defaults to enabled (`OFFLINE_ENFORCE_ENTITLEMENT=true`) for priced content. Free/unpriced chapters are explicitly marked as not requiring an entitlement and do not receive an artificial expiry.
   - Chapter access recognises both a direct chapter purchase and an active book purchase, matching the online content-access policy.
   - The Android app checks both the expiry time and the manifest owner. Expired packages remain stored but are locked; opening one explains that access expired and offers the Plans screen.
   - After repurchase, **Refresh access** requests the current manifest. If the content checksum has not changed, the same per-user manifest is reused and the existing downloaded resources are retained.
   - Old local manifests without a verified user owner are treated as unverified. They are not deleted; connect once and refresh access to bind/verify them for the signed-in account.

## Apply the patch

1. Extract the ZIP into the project root, preserving the relative paths, and allow the listed files to be replaced.
2. Start the backend with the normal Flyway-enabled profile. Flyway will apply `V23__user_scoped_offline_entitlements.sql` and `V24__offline_entitlement_policy.sql`.
3. Ensure the backend environment has:
   ```ini
   OFFLINE_ENFORCE_ENTITLEMENT=true
   ```
   If an existing `.env` explicitly sets it to `false`, change it to `true` for paid offline packages.
4. Build and install the Android app. Room automatically migrates the local database from v6 to v9 without deleting the downloaded files. Old packages will show **Verify access online** until refreshed.
5. Before testing offline downloads/math rendering, install the MathJax assets (see below).

## MathJax prerequisite in the supplied source archive

The uploaded source archive has an empty `android/app/src/main/assets/mathjax/` directory, while the offline worker expects the bundled MathJax renderer. The patch does not invent or include unverified binary assets. From the `android` directory, run the existing installer:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\install-mathjax-assets.ps1
```

This requires Node/npm and network access. Offline math rendering and the full offline-download flow cannot be considered verified until the required assets exist and their configured checksum/size match the backend settings.

## Build commands

From the project root:

```bash
cd backend
mvn clean test
```

```bash
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The current execution environment could not download the Gradle distribution and did not have Maven installed, so full backend/Android builds and device integration tests were not run here. See `TEST_RESULTS.md` for the exact checks completed.
