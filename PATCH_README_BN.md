# HSC Android Reader Fixes Patch

## Included changes

### Backend
- `AcademicCatalogService.java`: resolve a published solution in the question's resolved language first, then fall back to another published language or the legacy published pointer. Draft/current versions are never exposed.
- `QuestionSearchRepository.java`: fix published version selection when Search language is `All`, including multilingual publication state.
- `StudentChapterContentService.java`: batch-load lightweight question previews for chapter/practice lists to reduce per-question query fan-out; include `finalAnswer` in the chapter-content solution projection; align legacy published solution language fallback.

### Android
- `QuestionDetailFragment.java`: clearly indicate when the published solution is available in a different language.
- `QuestionListFragment.java`: show a dedicated premium-access dialog for HTTP 403 chapter access denial.
- `PlansFragment.java`, `CommerceApi.java`, `CommerceRepository.java`, `CommerceViewModel.java`: remove app-initiated checkout/manual payment portal calls; plans are informational and the app remains reader-only.
- `SupportFragment.java` and `fragment_support.xml`: add configurable email, WhatsApp, Facebook, website, privacy-policy and terms destinations.
- `ProfileFragment.java`, `fragment_profile.xml`, `main_nav.xml`: add Help & Support navigation.
- `strings.xml`: add blank configuration values for official contact/legal destinations.
- `build.gradle`, `AndroidManifest.xml`: make cleartext HTTP debug-only, require HTTPS API base URL for release tasks, and remove the obsolete app-side payment-return deep link.

### Documentation
- `docs/ANDROID_READER_PLAY_POLICY_AND_WEBSITE_PLAN_BN.md`: root-cause notes, Play policy approach, release checklist and website scope.

## Configuration required before release

Set `HSC_API_BASE_URL` (or Gradle property `-PHSC_API_BASE_URL`) to the production HTTPS API endpoint for release builds. Release tasks fail if the endpoint is not HTTPS.

Set the following values in `android/app/src/main/res/values/strings.xml` to verified organisation-owned destinations:
- `support_email`
- `support_whatsapp_group_url`
- `support_facebook_page_url`
- `support_website_url`
- `privacy_policy_url`
- `terms_url`

No guessed links or email addresses were inserted. Empty values hide the related buttons.

## Important operational note about missing solutions

The Android detail endpoint only displays published solution versions. If a solution has no published version in any language, it will still correctly show as unavailable. It must be reviewed and published through the existing Admin solution workflow. The current Admin UI does not expose that workflow clearly; adding those controls is a separate Admin/Web task. Do not change the reader API to expose draft solutions.

## Verification

- XML parsing: all Android XML resources in the source tree parsed successfully.
- Android Gradle tests/build: not run; Gradle wrapper attempted to download Gradle 8.13 but the environment could not resolve `services.gradle.org`.
- Backend compile: not run; Maven executable is not installed in this environment.
- Database integration/performance tests: not run; no staging database is connected.

Apply to a backup/staging copy first. Run Android build, backend tests, Flyway validation, database integration tests and Play internal testing before production.
