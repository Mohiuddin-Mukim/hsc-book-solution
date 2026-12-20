# Android Student App UI/UX Refresh — Phase 19

## Implementation approach

- Native Android XML + Material Components is retained. No Compose migration was introduced.
- Existing `main_nav.xml` is intentionally unchanged. Fragment IDs, action IDs, arguments, defaults, and pop behavior remain exactly as supplied.
- Existing fragments, adapters, repositories, ViewModels, API contracts, Room/offline logic, and click listeners remain in place. The changes are presentation and activity-shell wiring only.

## Design tokens

### Light
- Primary: `#174A8B` (academic royal blue)
- Primary dark: `#103761`
- Secondary: `#18A999` (teal)
- App surface: `#FAFAFA`
- Card/reader surface: `#FFFFFF`
- Primary text: `#16202A`
- Secondary text: `#607080`
- Divider: `#D9E0E7`

### Dark
- Primary: `#79A9E8`
- Secondary: `#5FD6C8`
- App surface: `#10151B`
- Card/reader surface: `#182029`
- Primary text: `#F1F5F9`
- Secondary text: `#AAB7C4`
- Divider: `#2C3742`

## Typography and component rules

- System sans font stack is retained for strong Bangla/English fallback support.
- Material cards use 18dp rounded corners, subtle 2dp elevation, and divider strokes.
- Buttons use 14dp corners, minimum 48dp height, and sentence-case labels.
- Existing reader and question text sizes/line spacing are preserved where they are tied to content rendering; no content text is truncated by this patch.
- Hard-coded white card backgrounds are changed to theme-aware `reader_card`; register text colors are changed to theme-aware primary text.

## Bottom navigation

Four top-level destinations:
1. Home — study dashboard and subject entry.
2. Search — find questions/content.
3. Offline — downloaded content.
4. Profile — account, plans, bookmarks, devices, transactions, appearance.

The bottom bar is shown only on these four destinations. It is hidden for login/register/forgot-password and all deep content/reader/detail destinations. Navigation is connected through `NavigationUI.setupWithNavController`, which uses the existing destination IDs. The navigation graph itself is not changed.

## Page-by-page layout blueprint

- Home: retain subject catalogue, search entry, network/logout status; move primary utility destinations to bottom navigation/profile. Legacy home shortcut views remain in the layout with their IDs/listeners but are hidden to avoid duplicate navigation controls.
- Search: theme-aware surface and card palette; existing query/filter/result behavior retained.
- Offline downloads: theme-aware list/refresh/error states; promoted to a first-class bottom destination.
- Profile: existing all-in-one profile sections retained; appearance selector added with Light, Dark, and System choices.
- Paper / Book: consistent catalog hierarchy, metadata cards, and theme-aware surfaces.
- Edition / Chapter: consistent catalog hierarchy and existing navigation arguments retained.
- Question list: existing question rows receive theme-aware card surfaces and contrast.
- Question detail: existing reader and solution structure is retained to protect MathJax, language, bookmark, and solution-step behavior; surfaces follow day/night tokens.
- Bookmarks, plans, devices, transaction history: existing screen-specific actions and data bindings remain; card and input surfaces are theme-aware.
- Login, registration, forgot password: authentication flow and IDs remain unchanged; text/card colors adapt to day/night mode.

## Theme preference

`ThemeManager` stores `light`, `dark`, or `system` in the existing `ui` SharedPreferences file. Profile > Security > Appearance opens a three-choice selector. The chosen mode is applied through `AppCompatDelegate` and survives process restarts.

## Non-breaking checks

- `main_nav.xml` is not modified.
- No fragment/action/argument IDs are removed or renamed.
- No ViewModel, repository, API, database, or backend files are changed.
- Bottom navigation uses existing destination IDs and hides on deep routes.
