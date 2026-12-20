# Bilingual Chapter Import & Admin Workflow (Phase 24)

এই প্যাচে Admin-এর `Bulk Import` পেজে **Chapter Package Import · Bilingual** যুক্ত হয়েছে। এটি Backend-এর বিদ্যমান `HSC_CHAPTER_PACKAGE` v2.0 API ব্যবহার করে। একই Chapter-এ block/subsection ধরে ছোট batch import করা যায়।

## ১. কোন ভাষা কীভাবে লিখবেন

Canonical format-এ একটি Question-এর একটি primary version এবং সর্বোচ্চ একটি second-language `translations` entry থাকবে। উদাহরণে primary `BN`, translation `EN`। `BN`/`EN` এবং legacy `bn`/`en` গ্রহণ করা হয়; database-এ lowercase `bn`/`en` normalize হয়।

- Stem, MCQ option text, CQ subparts, solution summary/steps প্রতিটি language version-এর ভিতরে থাকবে।
- এক ভাষার options/solution অন্য ভাষার version-এ fallback হিসেবে কপি হয় না।
- Block/item-এর localized heading `metadata.titleBn` ও `metadata.titleEn`-এ রাখুন।
- Book/Chapter title `book.titleBn/titleEn` এবং `chapter.titleBn/titleEn`-এ পাঠান। `chapter.id` অবশ্যই selected `chapterId`-এর সমান হতে হবে। Book title সংরক্ষণের জন্য `book.id` বা `bookId` দিন।
- Source metadata: `sourceLabel`, `sourceYear`, `sourceTag`; Board/year/session: `boardYears[]` (`boardCode`, `boardName`, `year`, `session`)।

উদাহরণ:
```json
{
  "externalId": "PHY-CH02-Q-001",
  "questionType": "CQ",
  "languageCode": "BN",
  "stem": "নিউটনের দ্বিতীয় সূত্রটি লেখ।",
  "sourceLabel": "Board Exam",
  "sourceYear": 2024,
  "sourceTag": "Dhaka Board 2024",
  "boardYears": [
    {"boardCode": "DHAKA", "boardName": "Dhaka Board", "year": 2024, "session": "HSC"}
  ],
  "subparts": [{"label":"ক","body":"সূত্রটি লেখ।","marks":1}],
  "solution": {"summary":"সমাধান","steps":[{"title":"ধাপ ১","body":"F=ma"}]},
  "translations": [{
    "languageCode": "EN",
    "stem": "State Newton's second law.",
    "subparts": [{"label":"a","body":"State the law.","marks":1}],
    "solution": {"summary":"Solution","steps":[{"title":"Step 1","body":"F=ma"}]}
  }]
}
```

## ২. Subject অনুযায়ী block type

Backend block type: `WORKED_EXAMPLE`, `EXAMPLE`, `STUDENTS_WORK`, `EXERCISE`, `MCQ`, `CQ`, `SHORT_QUESTION`, `THEORY_MCQ`, `QUESTION_GROUP`, `TOPIC_GROUP`, `INSTRUCTION`, `PASSAGE`, `CUSTOM`।

- **Higher Mathematics:** `EXAMPLE` block-এ worked solution; `EXERCISE` block-এর ভিতরে `GROUP` item হিসেবে `1.1`, `1.2` ইত্যাদি; প্রশ্নে LaTeX/MathJax notation এবং step-by-step solution।
- **Physics:** `WORKED_EXAMPLE`, `CQ`, `SHORT_QUESTION`, `MCQ`; equation/diagram media manifest; দুই ভাষায় আলাদা solution।
- **Chemistry:** `WORKED_EXAMPLE`, `MCQ`, `CQ`, `SHORT_QUESTION`; chemical formula/equation stem ও solution-এ রাখুন।

`questionType` values: `MCQ`, `CQ`, `SHORT`, `NUMERICAL`, `OTHER`। Block type ও question type এক জিনিস নয়—যেমন `EXERCISE` block-এর child question `NUMERICAL` হতে পারে।

## ৩. Step 1 — Prepare & Upload

1. Admin → **Bulk Import** খুলুন।
2. `Chapter UUID`-তে আগে থেকে তৈরি থাকা Chapter-এর UUID দিন। এই import workflow নতুন Book/Paper/Chapter তৈরি করে না; selected Chapter অবশ্যই আগে Catalog Management-এ থাকতে হবে।
3. `Paste JSON` অথবা media থাকলে `ZIP + media` নির্বাচন করুন। ZIP-এর `content.json`-এ package JSON এবং media manifest-এর relative path থাকা প্রয়োজন।
4. এক package-এ একটি বা কয়েকটি block রাখুন। বড় chapter-কে block/subsection ধরে ভাগ করুন।
5. প্রতিটি batch-এর জন্য আলাদা `idempotency key` দিন; একই exact request retry করলে একই ফল ফেরত আসবে।
6. `Validate package` চাপুন। সব ERROR ঠিক না করা পর্যন্ত import button সক্রিয় হবে না।
7. `UPDATE_AS_NEW_VERSION` existing draft block-এ নতুন item append করে; একই item `externalId` থাকলে question-এর নতুন language version তৈরি/আপডেট করে এবং existing item reuse করে। Published/archived block import দিয়ে mutate করা হয় না।
8. Import শেষে prompt অনুযায়ী **Review Queue / Question Editor**-এ যান।

## ৪. Step 2 — Preview & Approve

1. Review Queue-তে submitted question দেখুন।
2. Question Editor-এ language selector/authoring controls দিয়ে BN ও EN আলাদাভাবে যাচাই করুন।
3. Stem, MCQ option text/correct answer, CQ subparts, solution summary/steps, LaTeX rendering, media এবং source/year/board metadata পরীক্ষা করুন।
4. Solution language status-ও আলাদাভাবে review করুন। Question approve করলেই solution version স্বয়ংক্রিয়ভাবে approve হয়েছে ধরে নেবেন না।
5. Block-এর status `SUBMITTED` হলে Chapter Content Builder-এ block title/metadata দেখে Approve করুন।

## ৫. Step 3 — Publish

1. Question Editor/authoring workflow-এ যে ভাষা live করবেন সেই language version publish করুন। EN ও BN আলাদা publication pointer ব্যবহার করে।
2. Chapter Content Builder-এ সংশ্লিষ্ট block `APPROVED` হলে Publish করুন। Block publish করার আগে প্রতিটি linked question-এর অন্তত একটি published language version থাকতে হবে।
3. Android-এ EN ও BN আলাদাভাবে খুলে যাচাই করুন। Published pointer ছাড়া draft/current version student view-তে প্রকাশ করা উচিত নয়।
4. Publish শেষে Admin UI-র prompt অনুযায়ী student app-এ দুই ভাষা, math formatting, MCQ option ও solution যাচাই করুন।

## ৬. Step 4 — Part-by-part / Incremental Upload

একই Chapter এবং একই block-এর জন্য:
- Part 1: `CREATE_ONLY`, block `externalId` যেমন `HM-CH01-EXERCISES`, item IDs `...1.1...`।
- Part 2: একই block `externalId`, mode `UPDATE_AS_NEW_VERSION`, নতুন item IDs `...1.2...`।
- একই item/question `externalId` আবার পাঠালে question-এর language version নতুন version হিসেবে তৈরি হবে; duplicate content item তৈরি হবে না।
- `SKIP_DUPLICATES` existing block পেলে পুরো block skip করে; existing item পেলে সেই item/subtree skip করে।
- প্রতিটি batch-এর idempotency key আলাদা রাখুন। Retry-তে একই key এবং একই payload ব্যবহার করুন।

Published block immutable: published block-এর মধ্যে import করে append করা যাবে না। Published content update করতে নতুন draft block revision externalId (যেমন `...-REV2`) ব্যবহার করুন এবং নতুন version review/publish করুন। Existing published question version-এর বদলে নতুন version pointer publish না করা পর্যন্ত student-facing published version অপরিবর্তিত থাকবে।

## ৭. Step 4 — Edit / Update Later

- Question stem/options/hints/solution: Content Library থেকে question খুলে Question Editor-এ নির্দিষ্ট language version edit করুন। Published version immutable; edit করলে নতুন version তৈরি/সাবমিট/approve/publish করতে হবে।
- Block title/order/metadata: Chapter Content Builder → Block → Edit; localized block headings `metadata.titleBn/titleEn`-এ রাখা হয়।
- Book/Chapter bilingual title: একই chapter package-এ `book` এবং `chapter` objects-এর `titleBn/titleEn` update করে `UPDATE_AS_NEW_VERSION` দিয়ে re-import করুন। Chapter ID এবং Book ID সঠিক হতে হবে। এগুলো catalog metadata, question-version approval pointer নয়—catalog response-এ আপডেটেড title দেখা যাবে; প্রশ্ন/solution publish pointer বদলাবে না।
- Source/year/board: Question-এর `sourceLabel`, `sourceYear`, `sourceTag`, `boardYears` update করে question version re-import করুন। `sourceLabel/sourceYear` shared question-level metadata—সব language version-এ একই থাকে এবং re-import-এর সময় catalog metadata হিসেবে update হয়; এটি আলাদা language publication pointer নয়। `sourceTag` ও board metadata version metadata/board-year relation-এ রাখা হয়।
- Published block edit নয়; নতুন block revision তৈরি করুন। Re-approval ও re-publish প্রয়োজন।

## ৮. Sample files

`docs/phase24/bilingual-samples/`:
- `higher-math-example.json`
- `higher-math-exercises.json`
- `physics-cq.json`
- `chemistry-mcq.json`
- `chunk-part-01.json`
- `chunk-part-02.json`

সব sample-এ `REPLACE_WITH_CHAPTER_UUID` আছে। নিজের বিদ্যমান Chapter UUID বসাতে হবে। Book title localization করতে চাইলে `book.id`-সহ root `book` object যোগ করুন; Chapter title localization-এর জন্য root `chapter` object-এ একই Chapter ID দিন।

## ৯. Safety notes / current scope

- Importer existing Chapter-এ কাজ করে; Book/Paper/Chapter create করে না।
- Question/solution bilingual content language-version tables-এ থাকে; catalog Book/Chapter localized titles additive `title_en/title_bn` fields-এ থাকে।
- ZIP media workflow requires `PERM_MEDIA_MANAGE` in addition to content create permission.
- এই patch-এর source checks ZIP integrity, JSON structure, TypeScript syntax and Maven tests where environment permits. Production database, live Android app and real media storage must still be smoke-tested after deployment.
