# Offline-first architecture & operations (Bangla)

## ১. System flow

```text
Android UI
  ├─ Online catalog request ──> Backend catalog API
  │       └─ successful navigation/list response -> Room catalog_cache
  ├─ Offline catalog navigation -> Room catalog_cache (stale metadata allowed)
  ├─ Question detail request
  │       ├─ online -> Backend -> render (NOT automatically copied to catalog_cache)
  │       └─ offline -> exact question+language+version in completed offline manifest?
  │                    ├─ yes -> verify entitlement/checksum -> render
  │                    └─ no -> "Your content is not downloaded yet..." prompt
  ├─ Explicit chapter/book download -> WorkManager ManifestDownloadWorker
  │       └─ question details + required media -> offline_content/files + manifest checksums
  └─ AnalyticsTracker -> Room analytics_event_queue
          └─ one-time + periodic WorkManager (CONNECTED constraint)
                    -> POST /api/v1/analytics/events/batch
                         -> analytics_event (idempotent UUID)
                              -> Admin /analytics -> aggregate + raw event filters
```

## ২. Cache policy

- Subject, paper, book, edition, chapter pages এবং question-list metadata local Room cache-এ রাখা হয়।
- Chapter block index cache-এ question ID/type/marks/numbering metadata থাকে; stem, solution, hints, options, answer ও media payload বাদ দেওয়া হয়।
- Full question detail স্বয়ংক্রিয়ভাবে catalog browsing থেকে cache হয় না।
- Full detail কেবল explicit offline manifest download-এর মাধ্যমে `offline_content`-এ যায়; language ও version key আলাদা।
- Cache row-তে `fetchedAtEpochMs` এবং optional `serverVersion` থাকে। Online request সফল হলে cache replace হয়; offline হলে সর্বশেষ cache fallback হিসেবে দেখানো হয়।
- Offline detail অনুপস্থিত হলে app download করার নির্দেশনা দেখায়। আগে download করা detail entitlement, account owner ও checksum validation পাস করলেই খোলে।

## ৩. Analytics reliability

- Local queue-তে UUID event ID, event time, JSON properties এবং event তৈরির সময়কার `ownerUserId` durable Room row হিসেবে থাকে। অন্য account sign-in করলে আগের account-এর queue নতুন account-এর নামে upload হয় না; আগের account পুনরায় sign-in করলে sync হবে। Upgrade-এর আগে তৈরি account-unknown legacy queue row স্বয়ংক্রিয়ভাবে কোনো account-এ assign করা হয় না।
- `captureMode=OFFLINE|ONLINE`, `clientPlatform`, `appVersion`, feature/screen/chapter/question context server-এ আলাদা searchable columns-এ রাখা হয়।
- প্রতিটি event insert-এর পরে network-constrained one-time upload schedule হয়; পাশাপাশি ১৫ মিনিটের periodic WorkManager task network ফিরে এলে queued data পাঠায়। App বন্ধ থাকলেও WorkManager OS scheduling-এর মাধ্যমে চালাতে পারে।
- Backend একই UUID দ্বিতীয়বার পেলে `ON CONFLICT DO NOTHING` করে; response-এর `accepted + duplicates` পুরো batch-এর সমান না হলে Android queue clear করে না।
- HTTP error, auth error, malformed batch বা timeout হলে pending rows রাখা হয় এবং retry হয়।
- Analytics payload-এ precise location, IP, email, phone বা hardware device identifier পাঠানো হয় না।

## ৪. Backend / Admin

- Migration: `V27__offline_analytics_metadata.sql` — event types, offline capture metadata, app context columns ও indexes।
- Batch endpoint: `POST /api/v1/analytics/events/batch` (authenticated student session)।
- Admin raw event endpoint: `GET /api/v1/analytics/admin/events?from=YYYY-MM-DD&to=YYYY-MM-DD&userId=<UUID>&feature=<text>&eventName=<name>&offlineOnly=true|false&limit=200`।
- Admin route: `/analytics` (existing `ANALYTICS_READ` permission)। Student UUID, feature/screen/chapter, event type এবং offline/online capture filter ব্যবহার করা যায়।
- Offline-captured মানে event device-এ offline অবস্থায় তৈরি হয়েছিল; `syncReceivedAt` হলো backend event গ্রহণের সময়।

## ৫. Deployment / smoke test

1. Backend deploy-এর আগে database backup নিন; deploy-এর সময় Flyway V27 apply হয়েছে কি না যাচাই করুন।
2. Admin build/deploy করুন এবং `ANALYTICS_READ` permission-যুক্ত account দিয়ে `/analytics` খুলুন।
3. Android app update করুন। Existing Room database-এর version 9 থেকে 10 migration স্বয়ংক্রিয়ভাবে চলবে; catalog cache table এবং analytics queue-এর account scope column তৈরি হবে।
4. Online অবস্থায় Subject → Book → Chapter খুলুন; তারপর airplane mode চালু করে ওই navigation পুনরায় খুলুন। পূর্বে দেখা list/index cache থেকে দেখাতে হবে।
5. এমন একটি question detail খুলুন যা offline package-এ download করা হয়নি। Internet বন্ধ থাকলে download prompt আসতে হবে।
6. Chapter/Book-এর explicit Download চাপুন; WorkManager `SUCCEEDED` হলে manifest checksum intact এবং Downloaded status দেখুন। তারপর airplane mode-এ detail পড়ুন।
7. Offline-এ chapter/block/question view করুন, app background-এ দিন, network ফিরিয়ে আনুন। App না খুলেও WorkManager upload চেষ্টা করবে (OS battery/background policy সাপেক্ষে)।
8. Admin raw event table-এ একই student ID দিয়ে `Offline-captured` filter করুন; `Event time` পুরোনো offline time এবং `Received` পরের sync time হওয়া উচিত।

## ৬. Platform limitation / privacy note

- Android force-stop (Settings → Force stop) অবস্থায় OS WorkManager job-ও চালায় না; app পরেরবার manually চালু না হওয়া পর্যন্ত background sync স্থগিত থাকতে পারে। সাধারণ background/closed state-এ WorkManager চালাতে পারে, তবে Doze, battery optimization ও OEM policy execution delay করতে পারে।
- Device/user-level analytics access control ও retention policy production environment-এ বজায় রাখতে হবে। Dashboard raw event payload দেখায় না; শুধু নির্দিষ্ট context columns দেখায়।
- এই patch static source-level validation-এর জন্য প্রস্তুত; production DB, real Android device, backend deployment এবং background sync-এর end-to-end acceptance test deploy environment-এ চালাতে হবে।
