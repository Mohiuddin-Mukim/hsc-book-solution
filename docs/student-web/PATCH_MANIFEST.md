# Student Web patch manifest

## Scope

- New Next.js student web files: **71**
- New integration documents/config notes: **5** (including this manifest)
- Updated existing project files: **3**
- Backend source and database migrations: **0**
- No offline/download implementation is added to the web application.

## Main capabilities

- Next.js 15 App Router, TypeScript, Tailwind CSS v4, shadcn/ui primitives, next-themes, Zustand, TanStack Query, Framer Motion and Lucide.
- Bilingual public landing page, dynamic plans, login/register/Google/OTP reset, student dashboard, catalogue navigation, lazy MathJax reader, authenticated media zoom, bookmarks, search, checkout, transactions, profile, avatar, devices and support/policy pages.
- Manual payment continues to use the existing Vite payment portal; that portal now shares the `hsc_language` preference and has a Bangla/English switch.
- Online-only boundary: no service worker, content cache, offline download, offline manifest, or offline sync.

## Updated existing files

- `README.md`
- `payment-portal/src/App.tsx`
- `payment-portal/src/style.css`

## New documentation files

- `docs/student-web/API_GAPS.md`
- `docs/student-web/BACKEND_ENV_ADDITIONS.env`
- `docs/student-web/IMPLEMENTATION_NOTES.md`
- `docs/student-web/TEST_RESULTS.md`
- `docs/student-web/PATCH_MANIFEST.md` (this file)

## New student-web files

- `student-web/.env.example`
- `student-web/.eslintrc.json`
- `student-web/.gitignore`
- `student-web/README.md`
- `student-web/app/(public)/forgot-password/page.tsx`
- `student-web/app/(public)/login/page.tsx`
- `student-web/app/(public)/plans/[planId]/page.tsx`
- `student-web/app/(public)/plans/page.tsx`
- `student-web/app/(public)/privacy/page.tsx`
- `student-web/app/(public)/register/page.tsx`
- `student-web/app/(public)/reset-password/page.tsx`
- `student-web/app/(public)/support/page.tsx`
- `student-web/app/(public)/terms/page.tsx`
- `student-web/app/(student)/bookmarks/page.tsx`
- `student-web/app/(student)/checkout/page.tsx`
- `student-web/app/(student)/dashboard/page.tsx`
- `student-web/app/(student)/devices/page.tsx`
- `student-web/app/(student)/layout.tsx`
- `student-web/app/(student)/library/[subjectId]/papers/[paperId]/books/[bookId]/chapters/[chapterId]/page.tsx`
- `student-web/app/(student)/library/[subjectId]/papers/[paperId]/books/[bookId]/page.tsx`
- `student-web/app/(student)/library/[subjectId]/papers/[paperId]/books/page.tsx`
- `student-web/app/(student)/library/[subjectId]/papers/page.tsx`
- `student-web/app/(student)/library/page.tsx`
- `student-web/app/(student)/profile/page.tsx`
- `student-web/app/(student)/reader/[questionId]/page.tsx`
- `student-web/app/(student)/search/page.tsx`
- `student-web/app/(student)/transactions/page.tsx`
- `student-web/app/error.tsx`
- `student-web/app/globals.css`
- `student-web/app/layout.tsx`
- `student-web/app/loading.tsx`
- `student-web/app/not-found.tsx`
- `student-web/app/page.tsx`
- `student-web/app/robots.ts`
- `student-web/app/sitemap.ts`
- `student-web/components.json`
- `student-web/components/alert.tsx`
- `student-web/components/auth-form.tsx`
- `student-web/components/auth-guard.tsx`
- `student-web/components/brand.tsx`
- `student-web/components/empty-state.tsx`
- `student-web/components/footer.tsx`
- `student-web/components/google-signin.tsx`
- `student-web/components/header.tsx`
- `student-web/components/landing.tsx`
- `student-web/components/language-sync.tsx`
- `student-web/components/math-content.tsx`
- `student-web/components/media-image.tsx`
- `student-web/components/mobile-nav.tsx`
- `student-web/components/plan-card.tsx`
- `student-web/components/profile-avatar.tsx`
- `student-web/components/providers.tsx`
- `student-web/components/shell.tsx`
- `student-web/components/student-pages.tsx`
- `student-web/components/ui/badge.tsx`
- `student-web/components/ui/button.tsx`
- `student-web/components/ui/card.tsx`
- `student-web/components/ui/input.tsx`
- `student-web/lib/api.ts`
- `student-web/lib/contracts.ts`
- `student-web/lib/i18n.ts`
- `student-web/lib/types.ts`
- `student-web/lib/utils.ts`
- `student-web/next-env.d.ts`
- `student-web/next.config.ts`
- `student-web/package.json`
- `student-web/postcss.config.mjs`
- `student-web/public/brand/hsc-academic-logo.svg`
- `student-web/store/app-store.ts`
- `student-web/tsconfig.json`
- `student-web/tsconfig.tsbuildinfo`

## Apply

Extract this ZIP at the monorepo root, preserving paths. It adds `student-web/`, adds `docs/student-web/`, and updates the three existing files listed above. Merge environment additions from `docs/student-web/BACKEND_ENV_ADDITIONS.env` into your private backend `.env`; do not overwrite your database password, JWT secret, payment credentials or SMTP credentials.
