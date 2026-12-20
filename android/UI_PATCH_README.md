# HSC Student — UI/UX redesign patch (XML + Material 3, Java)

Extract into `frontend/android/` (paths start with `app/src/main/...`). Overwrites changed files, adds new ones.
No backend, ViewModel, repository, DB, or API file is touched. `PATCH_README.md` from the previous patch is unaffected.

## Non-breaking contract
- main_nav: every fragment id, action id, argument name/type/default and popUpTo is unchanged.
  Only two actions were ADDED (additive): `action_home_to_bookmarks`, `action_home_to_question`.
- Every `R.id.*` that existing Java reads still exists with a compatible view type (verified by script: all
  resource references resolve, no duplicate ids per layout).
- Auth screens (login / register / forgot) keep their layouts; they pick up the new theme automatically.

## What changed
Theme/design system: values/{colors,themes,styles,dimens,strings}.xml, values-night/colors.xml, color/nav_*.xml,
drawable/* (24 vector icons, tags, cards, hero), menu/bottom_nav_menu.xml
Shell: activity_main.xml, MainActivity.java (bottom nav, top bar for deep screens, edge-to-edge insets, logout from any screen)
Theme toggle: theme/ThemeManager.java (System/Light/Dark, persisted), HscApplication.java (apply at launch),
              Profile > Appearance, Home quick toggle
Screens: Home, Papers, Books, Editions, Chapters, Question list, Reader, Search, Bookmarks, Offline, Plans,
         Devices, Transactions, Profile (+ item layouts)

## Needs a build on your machine
Gradle could not run in the authoring sandbox (no network), so this is NOT compiled. Run:
`./gradlew assembleDebug lint` and fix anything the compiler reports. Expected zero changes to build.gradle
(material 1.13.0 / navigation 2.9.4 already present).
