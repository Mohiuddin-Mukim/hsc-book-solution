# Admin Subject / Paper / Author JSON Backup & Restore (বাংলা)

## কী যোগ হয়েছে

Admin sidebar-এ **JSON Backup & Restore** নামে নতুন পেজ যোগ হয়েছে: `/data-transfer`। এটি বর্তমান Catalog schema-এর ওপর কাজ করে; আলাদা database migration প্রয়োজন নেই।

### Export
1. Admin-এ `CONTENT_READ` permission দিয়ে প্রবেশ করুন।
2. **JSON Backup & Restore** খুলুন।
3. Subject নির্বাচন করুন। Paper নির্বাচন না করলে ওই Subject-এর সব Paper export হবে।
4. Author নির্বাচন ঐচ্ছিক। Author filter Book-এর JSONB `metadata`-এর `author`, `authorName`, `writer` অথবা `authors` field থেকে আসে।
5. **Download JSON export** চাপুন।

Export snapshot-এ Subject/translation, Paper, Book/Edition, Chapter, Topic, Content Block/Item (nested parent relationship-সহ), Question, EN/BN Question Version, MCQ option/explanation, Solution/Version/Step, question language publication state, source/year/board, tags, classification, question-topic link এবং media asset descriptors থাকে।

### Import / Restore
1. Destination environment-এ database migration সম্পূর্ণ এবং `en`/`bn` language seed উপস্থিত নিশ্চিত করুন।
2. **JSON Backup & Restore**-এ `.json` snapshot নির্বাচন করুন। সর্বোচ্চ UI file size 30 MB। Export-এর জন্য `CONTENT_READ`; Import/Restore-এর জন্য `CONTENT_CREATE` এবং `CONTENT_EDIT`—দুই permission-ই প্রয়োজন।
3. **Validate JSON (dry run)** চাপুন। এতে JSON format/schema version, UUID uniqueness, required tables, এবং প্রধান parent-child reference যাচাই হয়; database-এ কোনো row লেখা হয় না।
4. Validation summary ঠিক থাকলে **Import validated dataset** চাপুন এবং confirmation দিন।
5. Backend এক transaction-এ data restore করে। কোনো relational/constraint error হলে transaction rollback হবে।
6. Created / Updated / Skipped count দেখে ফলাফল যাচাই করুন। একই snapshot একই IDs দিয়ে আবার import করলে অপরিবর্তিত rows skipped হবে; duplicate rows তৈরি হবে না।

## JSON contract

Root shape:

```json
{
  "format": "HSC_ACADEMIC_CATALOG_SNAPSHOT",
  "schemaVersion": 1,
  "exportedAt": "2026-12-17T10:00:00Z",
  "filters": {
    "subjectId": "SUBJECT_UUID",
    "paperId": "PAPER_UUID",
    "author": "Reference Author"
  },
  "tables": {
    "subject": [],
    "subject_translation": [],
    "paper": [],
    "book": [],
    "book_edition": [],
    "chapter": [],
    "topic": [],
    "content_block": [],
    "content_item": [],
    "question": [],
    "question_version": [],
    "solution": [],
    "solution_version": [],
    "solution_step": [],
    "mcq_option": [],
    "mcq_explanation": [],
    "question_language_state": [],
    "solution_language_state": []
  }
}
```

উপরের sample-এ array-গুলো সংক্ষিপ্তভাবে ফাঁকা দেখানো হয়েছে; বাস্তব export-এ সব table array এবং সম্পূর্ণ row data থাকবে। Import-এর জন্য বাস্তব export file ব্যবহার করুন।

## Safety ও relational integrity

- Original UUID রাখা হয়; import নতুন UUID তৈরি করে না।
- Same primary key থাকলে row-এর data পরিবর্তিত হলে update হয়; একই থাকলে skipped হয়।
- Question/solution current ও published version pointers সব version insert হওয়ার পরে restore হয়, যাতে circular foreign-key ordering সমস্যা না হয়।
- Nested content item parent-গুলো parent-first order-এ insert হয়; parent cycle বা cross-block parent validation error দেয়।
- Creator `created_by` references restore-এ NULL করা হয়, কারণ source environment-এর staff user IDs destination-এ নাও থাকতে পারে।
- Import transaction atomic: কোনো DB constraint error হলে partial restore commit হয় না।
- JSON import endpoint `PERM_CONTENT_CREATE` চায়; export/filter endpoint `PERM_CONTENT_READ` চায়।

## Author ও Book-Chapter relation সম্পর্কে বর্তমান schema সীমা

বর্তমান database-এ আলাদা `author` entity বা `book_chapter` join table নেই। Author তথ্য Book-এর `metadata` JSONB field-এ থাকলে তা দিয়ে author filter কাজ করে। Chapter-এর সঙ্গে Book-এর সরাসরি ownership relation নেই; Chapter Paper-এর child এবং Book-এর `paper_id` একই Paper-কে reference করে। তাই Author filter matching Book/Edition rows সীমিত করে, কিন্তু নির্বাচিত Paper-এর Chapter hierarchy সম্পূর্ণ export করে। ভবিষ্যতে প্রকৃত author-wise chapter-level partition দরকার হলে `book_author` এবং `book_chapter` relation schema যোগ করতে হবে।

## Media handling

JSON-এ `media_asset` descriptors ও attachment references থাকে, কিন্তু binary image/file content JSON-এ embed করা হয় না। Destination-এ একই media asset ID এবং storage object থাকলে attachment restore হবে। Asset অনুপস্থিত থাকলে cover pointer NULL হবে এবং media attachment skip হবে; Media Library দিয়ে asset re-upload/relink করতে হবে।

## Deployment checklist

1. Source DB backup নিন।
2. Staging environment-এ subject-only export নিয়ে restore পরীক্ষা করুন।
3. EN/BN question versions, solution steps, nested content items এবং board/year metadata যাচাই করুন।
4. Media asset references পরীক্ষা করুন।
5. Import summary এবং audit log যাচাই করে তারপর production restore করুন।

**Note:** Import is a data merge/upsert, not a destructive mirror. Destination-এ snapshot-এ নেই এমন existing rows delete/archive করা হয় না। Exact mirror দরকার হলে আলাদা explicit replace workflow ও backup/confirmation যোগ করতে হবে।
