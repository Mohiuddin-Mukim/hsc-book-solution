# HSC Academic Solution — Admin User Manual (Phase 22)

এই নির্দেশিকাটি আপলোড করা প্রজেক্টের বর্তমান বাস্তবায়ন অনুযায়ী তৈরি। Admin Dashboard: `admin/` (React + TypeScript), Backend: `backend/` (Spring Boot), Database: PostgreSQL + Flyway এবং Student App: `android/`। আগে থেকে প্রয়োগ করা Flyway migration কখনো সম্পাদনা করবেন না; নতুন পরিবর্তনের জন্য নতুন migration ব্যবহার করতে হবে।

## ১. Subject → Paper → Book → Chapter তৈরি

1. সক্রিয় Admin/Editor account দিয়ে Admin Dashboard-এ প্রবেশ করুন।
2. **Catalog & Content Management** খুলুন।
3. **Book management** অংশে প্রথমে Subject নির্বাচন করুন। ঐ Subject-এর Paper-গুলোই Paper dropdown-এ আসবে। Subject-wide বই হলে Paper ফাঁকা রাখা যাবে; নির্দিষ্ট পত্রের বই হলে একই Subject-এর Paper নির্বাচন করুন।
4. **Paper management** অংশে বর্তমান Subject-এর অধীনে Paper তৈরি করুন। Code হিসেবে `1ST` / `2ND`, নাম এবং Paper number ব্যবহার করুন।
5. **Chapter management** অংশে Subject নির্বাচন করে তারপর Paper নির্বাচন করুন। এখন কেবল ঐ Subject-এর Paper এবং নির্বাচিত Paper-এর Chapter দেখাবে। Chapter code যেমন `CH01`, `CH02` দিন এবং display order ধারাবাহিক রাখুন।
6. প্রয়োজনীয় Chapter-এর পাশে **Open Content Builder** চাপুন।

**Filtering-এর নিয়ম:** একটি Chapter একটি নির্দিষ্ট Paper-এর অধীনে থাকে এবং একটি Paper একটি নির্দিষ্ট Subject-এর অধীনে থাকে। তাই Subject আগে, Paper পরে নির্বাচন করতে হবে। Backend-এর Paper query-তে এখন `subjectId` বাধ্যতামূলক এবং `findBySubjectIdOrderByDisplayOrderAsc` ব্যবহার করা হয়েছে। Chapter query নির্বাচিত `paperId` দিয়ে চলে। Archived Chapter সক্রিয় picker-এ দেখানো হয় না।

## ২. পুরো Chapter-এর প্রশ্ন একসাথে তৈরি ও Upload (Bulk Generate & Upload)

একটি সম্পূর্ণ অধ্যায়ের জন্য সুপারিশকৃত পদ্ধতি হলো **Chapter Content Builder → Chapter package · JSON 2.0**।

1. আগে Subject, Paper, প্রয়োজনে Book এবং Chapter তৈরি করুন।
2. সঠিক Chapter-এর Content Builder খুলে উপরে দেখানো Chapter পরিচয় মিলিয়ে নিন।
3. একটি JSON package তৈরি করুন। Root-এ `schemaVersion: "2.0"`, `packageType: "HSC_CHAPTER_PACKAGE"` এবং সাজানো `blocks` array থাকতে হবে। প্রতিটি প্রশ্নের জন্য স্থায়ী ও unique `externalId` দিন।
4. ছবি না থাকলে JSON সরাসরি editor-এ paste করুন। ছবি থাকলে ZIP package ব্যবহার করুন; ZIP-এর root-এ `manifest.json` এবং manifest-এ উল্লেখ করা সব image file রাখুন।
5. Import mode নির্বাচন করুন:
   - `CREATE_ONLY`: একই `externalId` আগে থাকলে import ব্যর্থ হবে।
   - `UPDATE_AS_NEW_VERSION`: একই `externalId` থাকলে নতুন version তৈরি হবে।
   - `SKIP_DUPLICATES`: আগের প্রশ্ন অপরিবর্তিত রেখে duplicate বাদ যাবে।
6. প্রথমে **Validate package** চাপুন। সব Error ঠিক করুন; LaTeX warning বা unused media warning-ও যাচাই করুন।
7. Validation সফল হলে নতুন draft-গুলো review-তে পাঠাবেন কি না নির্বাচন করে **Import chapter package** চাপুন।
8. Import result-এর created/updated/skipped/failed সংখ্যা দেখুন। Chapter tree খুলে প্রশ্নসংখ্যা, ক্রম, ছবি ও solution যাচাই করুন।
9. Block review-তে submit করুন। Reviewer approve করবেন; অনুমোদিত Publisher publish করবেন। Student app-এ কেবল published content দেখানো হয়।

Chapter Package-এ একাধিক block, nested item, question, board/year, MCQ option, subpart, solution step, translation, tag, classification ও media reference সমর্থিত। নমুনা ফাইল `admin/public/templates/`-এ এবং schema `admin/public/schemas/hsc-chapter-package-2.0.schema.json`-এ আছে।

### Flat Bulk Import JSON (পুরোনো Question-row importer)

**Imports** পেজে JSON/CSV/XLSX/ZIP staged import-ও রয়েছে। JSON row-তে প্রয়োজনীয় field হলো `externalId`, `chapterId`, `questionType`, `languageCode`, `stem`। ঐচ্ছিক field: `difficulty`, `marks`, `finalAnswer`, `sourceLabel`, `sourceYear`, `mcqOptions`, `solution`, `media`।

```json
[
  {
    "externalId": "PHY-CH01-Q001",
    "chapterId": "REPLACE_WITH_CHAPTER_UUID",
    "questionType": "NUMERICAL",
    "difficulty": "MEDIUM",
    "languageCode": "bn",
    "marks": 2,
    "sourceLabel": "ঢাকা বোর্ড",
    "sourceYear": 2023,
    "stem": "একটি বস্তুর বেগ ...",
    "media": [
      { "path": "media/phy-q001.png", "caption": "প্রশ্নের চিত্র", "altText": "প্রদত্ত চিত্র", "role": "STATEMENT", "order": 0 }
    ],
    "solution": {
      "languageCode": "bn",
      "summary": "সমাধান",
      "steps": [
        { "stepNo": 1, "title": "প্রদত্ত", "body": "..." },
        { "stepNo": 2, "title": "হিসাব", "body": "...", "media": [
          { "path": "media/phy-q001-step2.png", "caption": "সমাধানের চিত্র", "altText": "ধাপ ২-এর চিত্র", "role": "ILLUSTRATION", "order": 0 }
        ] }
      ]
    }
  }
]
```

Legacy ZIP-এ `content.json` এবং JSON-এ উল্লেখ করা media file-গুলো রাখতে হবে। `path` ZIP-এর media root-এর relative path। Absolute path, `..`, backslash বা ZIP-এর বাইরে থাকা path গ্রহণযোগ্য নয়। Imports পেজে **Stage / Validate → Preview → Commit** অনুসরণ করুন। Stage/Preview কোনো প্রশ্ন publish করে না। একই file content-এর জন্য একই idempotency key পুনরায় ব্যবহার করলে আগের job ফেরত আসবে; পরিবর্তিত file-এর জন্য নতুন key ব্যবহার করুন। Commit-এর পরে error report দেখে সংশোধন করুন।

## ৩. Question ও Chapter Edit / Archive

- Catalog Management বা Content Library থেকে প্রশ্ন খুলে সম্পাদনা করুন। Draft save করলে editable draft version আপডেট/নতুন version হবে। Published version সরাসরি overwrite করা হয় না; নতুন version তৈরি করতে হবে।
- প্রশ্নের `Source / Board / Institution` এবং `Year` ঐচ্ছিক। উদাহরণ: `B.B` + `2021`, `BUET` + `2020`, `ঢাকা বোর্ড` + `2023`। তথ্য জানা না থাকলে ফাঁকা রাখুন; তখন badge দেখানো হবে না।
- Chapter Package 2.0-তে আগে থেকেই `boardYears: [{ "boardCode": "DHAKA", "boardName": "ঢাকা বোর্ড", "year": 2023 }]` সমর্থিত। Importer এগুলো board/year relation হিসেবে সংরক্ষণ করে। Explicit source label/year না থাকলে Bookmark card এই board/year থেকে badge তৈরি করে।
- Book ও Chapter-এর **Archive** soft archive; ইতিহাস/সম্পর্কিত তথ্য মুছে না দিয়ে active তালিকা থেকে সরায়। অনুমোদিত Admin-এর জন্য restore API-ও আছে। Question archive/restore-এও ইতিহাস সংরক্ষিত থাকে।
- Content Builder-এ block reorder করা যায়। Import করার পর `externalId` পরিবর্তন করবেন না; এটি duplicate শনাক্ত ও version update-এর স্থায়ী পরিচয়।

## ৪. Question / Solution-এ Image বা Figure যুক্ত করা

### পদ্ধতি A — Chapter Package ZIP (সম্পূর্ণ Chapter-এর জন্য সুপারিশকৃত)

Image bytes JSON-এর মধ্যে রাখবেন না। JSON-এ শুধু একটি স্থায়ী media reference থাকবে; ZIP-এ প্রকৃত ছবি থাকবে। এটি বর্তমান Phase 20/21-এর `mediaManifest` contract।

`manifest.json`-এর সংক্ষিপ্ত উদাহরণ:

```json
{
  "schemaVersion": "2.0",
  "packageType": "HSC_CHAPTER_PACKAGE",
  "chapterId": "REPLACE_WITH_CHAPTER_UUID",
  "mediaManifest": [
    {
      "externalId": "PHY-CH01-Q001-FIG1",
      "path": "media/phy-ch01-q001-fig1.png",
      "mimeType": "image/png",
      "sha256": "REPLACE_WITH_64_CHARACTER_SHA256",
      "size": 24567,
      "caption": "বৈদ্যুতিক বর্তনীর চিত্র",
      "altText": "রোধ ও ব্যাটারিসহ বর্তনী",
      "role": "DIAGRAM",
      "placement": "QUESTION"
    },
    {
      "externalId": "PHY-CH01-Q001-S1-FIG1",
      "path": "media/phy-ch01-q001-step1.png",
      "mimeType": "image/png",
      "sha256": "REPLACE_WITH_64_CHARACTER_SHA256",
      "caption": "সমাধানের চিত্র",
      "altText": "ধাপ ১-এর সহায়ক চিত্র",
      "role": "ILLUSTRATION",
      "placement": "SOLUTION_STEP"
    }
  ],
  "blocks": [
    {
      "externalId": "PHY-CH01-BLOCK1",
      "blockType": "EXERCISE",
      "items": [
        {
          "nodeType": "QUESTION",
          "externalId": "PHY-CH01-Q001-ITEM",
          "question": {
            "externalId": "PHY-CH01-Q001",
            "questionType": "NUMERICAL",
            "languageCode": "bn",
            "stem": "চিত্রটি দেখে ...",
            "mediaRefs": ["PHY-CH01-Q001-FIG1"],
            "solution": {
              "languageCode": "bn",
              "steps": [
                {
                  "title": "চিত্র বিশ্লেষণ",
                  "body": "প্রথমে ...",
                  "mediaRefs": ["PHY-CH01-Q001-S1-FIG1"]
                }
              ]
            }
          }
        }
      ]
    }
  ]
}
```

ZIP-এর root-এ `manifest.json` রাখুন এবং `mediaManifest.path`-এ দেওয়া exact path-এ image file রাখুন। `sha256`, byte size, MIME signature এবং extension মিলতে হবে। `mediaRefs`-এর প্রতিটি value অবশ্যই `mediaManifest.externalId`-এ থাকতে হবে। অঘোষিত/অব্যবহৃত file validation-এ ধরা পড়বে। Importer ZIP যাচাই করে media storage-এ bytes upload করে, media asset metadata তৈরি করে এবং সঠিক Question version বা Solution step-এর সঙ্গে attachment সংযুক্ত করে। PostgreSQL-এ image bytes নয়, asset metadata ও attachment relation থাকে।

Chapter Package schema-তে JPEG, PNG ও WebP অনুমোদিত। অর্থপূর্ণ `altText` ও caption দিন। Base64 image, নিজের কম্পিউটারের absolute path বা arbitrary URL প্রশ্নের JSON-এ দেবেন না; `externalId` reference ব্যবহার করুন।

### পদ্ধতি B — Admin Media Library (একটি/কয়েকটি ছবি আলাদাভাবে)

1. আগে Question draft save করে তার editable question-version ID নিন। Solution-এর ক্ষেত্রে সঠিক solution-step ID থাকতে হবে।
2. **Media Library** থেকে image upload করুন: `POST /api/v1/admin/media/upload`; multipart field `file`, optional `caption`, `altText`।
3. Response-এ পাওয়া `assetId` সঠিক Question version-এ যুক্ত করুন: `POST /api/v1/admin/question-versions/{versionId}/media`; অথবা Solution step-এ যুক্ত করুন: `POST /api/v1/admin/solution-steps/{stepId}/media`।
4. Role ও display order নির্ধারণ করুন। Student image delivery endpoint: `/api/v1/media/{assetId}`। Student content response-এ media metadata ও delivery URL থাকে।
5. Preview-তে image সঠিক স্থানে দেখা যাচ্ছে কি না যাচাই করুন। Replace/Detach Media Library workflow দিয়ে করুন; server-এর filesystem path JSON-এ লিখবেন না।

## ৫. Bookmark Note ও Source/Year Badge

Student প্রশ্নে Bookmark চাপলে সঙ্গে সঙ্গে একটি optional Note dialog পায়; Save করলে note-সহ bookmark তৈরি হয়, আর Skip note চাপলে note ছাড়া bookmark হয়। Bookmark list থেকেও পরে note সম্পাদনা করা যায়। Note user-এর নিজস্ব bookmark record-এ সংরক্ষিত হয়। Android bookmark card-এ note, note edit action এবং প্রশ্নের শিরোনামের ডান পাশে ছোট Source/Year badge দেখায়। Source ও Year—দুটিই না থাকলে badge hidden থাকবে। Chapter Package-এর `boardYears` থেকে পাওয়া তথ্য explicit source/year না থাকলে fallback হিসেবে ব্যবহৃত হয়।

## ৬. Staff User ও Role Management

**Staff & Roles** পেজ কেবল Super Admin-এর জন্য। এখানে unique email, display name, অন্তত ১২ অক্ষরের password এবং role দিয়ে staff account তৈরি করা যায়। Managed role: `SUPER_ADMIN`, `ADMIN`, `MODERATOR`, `CONTENT_EDITOR`।

- `SUPER_ADMIN`: পূর্ণ platform access এবং staff/role management।
- `ADMIN`: বিস্তৃত operational, content ও audit permission; এই staff-management API দিয়ে Super Admin তৈরি/assign করতে পারে না।
- `MODERATOR`: Content read ও review; default-এ content create/edit/publish permission নেই।
- `CONTENT_EDITOR`: Content read/create/edit ও media management; default-এ review/publish permission নেই।

Backend method-level authorization-ই চূড়ান্ত নিরাপত্তা। React menu থেকে কোনো item লুকানো backend security-এর বিকল্প নয়। Staff account তৈরি ও role পরিবর্তন কেবল Super Admin করতে পারে। এসব কাজ audit log-এ লেখা হয়। Bootstrap Super Admin password কাউকে দেবেন না; environment variable দিয়ে configure করে প্রথম login-এর পর password পরিবর্তন করুন।

## ৭. Audit Log

Dashboard-এর **Audit Ready** card-এ click করলে **Audit Log** পেজ খুলবে। এখানে timestamp, actor identity, actor-এর role, action, entity type/ID, before/after JSON এবং correlation ID দেখা যাবে। Action ও Entity দিয়ে filter করা যায়। Audit log পড়তে `PERM_AUDIT_READ` প্রয়োজন এবং Backend এই permission যাচাই করে। পুরোনো `audit_log` record এই patch-এ মুছে বা rewrite করা হয় না।

## ৮. Logo ও Splash Screen — ফাইলের নাম/ডিরেক্টরি

### Admin Web

- Logo: `admin/public/brand/hsc-academic-logo.svg`
- Splash artwork: `admin/public/brand/hsc-academic-splash.svg`
- Admin shell logo URL: `/brand/hsc-academic-logo.svg`
- Web startup splash `admin/index.html`-এ root mount হওয়ার আগের loading screen হিসেবে সেট করা আছে।
- Web-এর জন্য SVG ব্যবহার করুন; বড়/ছোট screen-এ sharp থাকে। Transparency-সহ logo-এর জন্য JPG ব্যবহার করবেন না। PNG দরকার হলে SVG থেকে export করুন।

### Android

- Vector logo / launcher artwork: `android/app/src/main/res/drawable/ic_hsc_brand.xml`
- Splash window background: `android/app/src/main/res/drawable/splash_background.xml`
- Theme configuration: `android/app/src/main/res/values/themes.xml` এবং `android/app/src/main/res/values-night/themes.xml`
- Manifest-এর application icon: `@drawable/ic_hsc_brand`

ভবিষ্যতে Play Store adaptive icon আলাদা করতে হলে `mipmap-anydpi-v26/`-এ foreground/background XML এবং প্রয়োজনমতো `mipmap-*`-এ density-specific PNG যোগ করতে হবে। বর্তমান প্যাচে Vector Drawable-ই app/manifest brand asset।

### Logo/Splash বদলানোর নিয়ম

উপরের exact filename অপরিবর্তিত রাখুন; নাম বদলালে সব reference update করতে হবে। Web-এ SVG, Android-এ Vector Drawable XML এবং প্রয়োজন হলে raster export হিসেবে PNG ব্যবহার করুন। Splash artwork portrait 9:16 composition-এ রাখুন। ছোট launcher icon-এর ভেতরে অতিরিক্ত লেখা দেবেন না। Light/Dark theme ও ছোট phone screen-এ পরীক্ষা করুন।

## ৯. Release ও Verification Checklist

- [ ] Backend test চালান এবং Flyway দিয়ে `V22__question_source_year_and_staff_admin.sql` apply হয়েছে নিশ্চিত করুন।
- [ ] Admin-এ `npm ci`, `npm run typecheck`, `npm run lint`, `npm test`, `npm run build` চালান।
- [ ] Math → 1st Paper নির্বাচন করে কেবল Math-এর Paper/Chapter দেখুন; Physics দিয়েও একই পরীক্ষা করুন।
- [ ] ছবি ছাড়া একটি Chapter Package এবং একটি Question image + Solution-step image-সহ ZIP package import করুন।
- [ ] Android Bookmark-এ Source/Year badge দেখা যায় এবং metadata না থাকলে badge hidden থাকে নিশ্চিত করুন।
- [ ] Super Admin দিয়ে Moderator ও Editor account তৈরি করে পৃথক session-এ API permission পরীক্ষা করুন।
- [ ] Dashboard → Audit Ready click করে Audit Log ও filter পরীক্ষা করুন।
- [ ] Web logo, web startup splash, Android launcher icon এবং Android splash পরীক্ষা করুন।

এই patch ZIP-এ কেবল পরিবর্তিত/নতুন project file এবং এই manual রয়েছে। একই base project-এর root-এ merge করুন; নিজের `.env` ও local-only file অক্ষত রাখুন।
