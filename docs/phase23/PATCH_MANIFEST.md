# Phase 23 Patch Manifest

Paths are relative to the project root.

## Backend
- `backend/src/main/java/bd/hscsolution/catalog/controller/PublicCatalogController.java`
- `backend/src/main/java/bd/hscsolution/catalog/dto/PublicCatalogDtos.java`
- `backend/src/main/java/bd/hscsolution/catalog/dto/SearchDtos.java`
- `backend/src/main/java/bd/hscsolution/catalog/repository/QuestionSearchRepository.java`
- `backend/src/main/java/bd/hscsolution/catalog/service/AcademicCatalogService.java`
- `backend/src/main/java/bd/hscsolution/catalog/service/SearchService.java`
- `backend/src/main/java/bd/hscsolution/offline/OfflineManifestDtos.java`
- `backend/src/main/java/bd/hscsolution/offline/OfflineManifestEntity.java`
- `backend/src/main/java/bd/hscsolution/offline/OfflineManifestRepository.java`
- `backend/src/main/java/bd/hscsolution/offline/OfflineManifestService.java`
- `backend/src/main/java/bd/hscsolution/offline/OfflineProperties.java`
- `backend/src/main/resources/application.yml`
- `backend/src/main/resources/db/migration/V23__user_scoped_offline_entitlements.sql` (new)
- `backend/src/main/resources/db/migration/V24__offline_entitlement_policy.sql` (new)

## Android
- `android/app/src/main/java/bd/hscsolution/student/AppContainer.java`
- `android/app/src/main/java/bd/hscsolution/student/AppDatabase.java`
- `android/app/src/main/java/bd/hscsolution/student/auth/AuthManager.java`
- `android/app/src/main/java/bd/hscsolution/student/auth/AuthTokens.java`
- `android/app/src/main/java/bd/hscsolution/student/auth/AuthViewModel.java`
- `android/app/src/main/java/bd/hscsolution/student/auth/PasswordResetViewModel.java`
- `android/app/src/main/java/bd/hscsolution/student/auth/SecureTokenStore.java`
- `android/app/src/main/java/bd/hscsolution/student/commerce/CommerceViewModel.java`
- `android/app/src/main/java/bd/hscsolution/student/content/CatalogModels.java`
- `android/app/src/main/java/bd/hscsolution/student/content/CatalogViewModel.java`
- `android/app/src/main/java/bd/hscsolution/student/content/ContentRepository.java`
- `android/app/src/main/java/bd/hscsolution/student/content/QuestionDetailViewModel.java`
- `android/app/src/main/java/bd/hscsolution/student/content/SearchViewModel.java`
- `android/app/src/main/java/bd/hscsolution/student/device/DeviceViewModel.java`
- `android/app/src/main/java/bd/hscsolution/student/network/ApiErrorMapper.java`
- `android/app/src/main/java/bd/hscsolution/student/network/UserFacingError.java` (new)
- `android/app/src/main/java/bd/hscsolution/student/offline/ManifestDownloadWorker.java`
- `android/app/src/main/java/bd/hscsolution/student/offline/OfflineManager.java`
- `android/app/src/main/java/bd/hscsolution/student/offline/OfflineManifestDao.java`
- `android/app/src/main/java/bd/hscsolution/student/offline/OfflineManifestEntity.java`
- `android/app/src/main/java/bd/hscsolution/student/offline/OfflineModels.java`
- `android/app/src/main/java/bd/hscsolution/student/profile/ProfileViewModel.java`
- `android/app/src/main/java/bd/hscsolution/student/theme/ThemeManager.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/BookAdapter.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/BookFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/BookmarksFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/ChapterAdapter.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/ChapterBlockAdapter.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/ChapterFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/DevicesFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/EditionFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/ErrorDialog.java` (new)
- `android/app/src/main/java/bd/hscsolution/student/ui/ForgotPasswordFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/HomeFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/LoginFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/OfflineDownloadsFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/PaperFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/PlansFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/ProfileFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/QuestionAdapter.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/QuestionDetailFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/QuestionListFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/RegisterFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/SearchFragment.java`
- `android/app/src/main/java/bd/hscsolution/student/ui/TransactionHistoryFragment.java`
- `android/app/src/main/res/drawable/splash_background.xml`
- `android/app/src/main/res/layout/fragment_question_list.xml`
- `android/app/src/main/res/layout/item_offline_package.xml`
- `android/app/src/main/res/layout/item_question.xml`
- `android/app/src/main/res/navigation/main_nav.xml`
- `android/app/src/main/res/values/strings.xml`
- `android/app/src/main/res/values/styles.xml`
- `android/app/src/main/res/values/themes.xml`
- `android/app/src/main/res/values-night/themes.xml`
- `android/app/src/test/java/bd/hscsolution/student/network/UserFacingErrorTest.java` (new)

## Documentation
- `docs/phase23/README.md` (new)
- `docs/phase23/PATCH_MANIFEST.md` (new)
- `docs/phase23/TEST_RESULTS.md` (new)
