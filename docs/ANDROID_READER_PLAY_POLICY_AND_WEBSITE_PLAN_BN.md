# Android Reader, Google Play Policy ও Website Plan

## Android-এ এই প্যাচের সিদ্ধান্ত

এই Android build-কে **consumption-only / reader app** হিসেবে রাখা হচ্ছে:

- অ্যাপে কোনো checkout শুরু হবে না।
- Plan screen-এ plan/access তথ্য থাকবে; `Choose plan` চাপলে ওয়েব checkout খোলা হবে না।
- Paid chapter-এ access না থাকলে neutral access dialog দেখাবে। আগে থেকেই ওয়েবসাইটে কেনা থাকলে একই account দিয়ে sign-in করার নির্দেশ থাকবে।
- অ্যাপের ভেতর থেকে payment URL, WebView checkout বা payment CTA দেওয়া হবে না।
- Premium entitlement server থেকে যাচাই হবে; শুধু UI-তে chapter unlock করে দেওয়া হবে না।

Google Play-এর Payments policy অনুযায়ী consumption-only app ব্যবহারকারীকে অন্য জায়গায় কেনা digital content consume করতে দিতে পারে; তবে অ্যাপের মধ্যে কেনার ব্যবস্থা রাখা যাবে না। এ ধরনের app-এ purchase option সম্পর্কে তথ্য দেওয়া যায়, কিন্তু direct purchase link বা prohibited payment CTA দেওয়া যাবে না। Bangladesh-কে বর্তমানে প্রকাশিত eligible external-billing market তালিকায় দেখা যাচ্ছে না; তাই এই প্যাচ reader-only পদ্ধতি অনুসরণ করছে। Release-এর সময় Play Console-এর সর্বশেষ country/program availability আবার যাচাই করতে হবে।

## প্রশ্নের সমাধান না দেখানোর তদন্ত

`AcademicCatalogService.publicDetail()`-এ প্রশ্নের প্রকাশিত ভাষা resolve হওয়ার পর সমাধানটি শুধু সেই নির্দিষ্ট ভাষার `solution_language_state` থেকে খোঁজা হচ্ছিল। একই প্রশ্নের বাংলা প্রশ্ন প্রকাশিত থাকলেও সমাধান যদি শুধু ইংরেজিতে প্রকাশিত থাকে, detail endpoint `solution.version=null` পাঠাত। অন্যদিকে chapter content service-এ প্রকাশিত অন্য ভাষার fallback ছিল। ফলে দুই reader path-এর আচরণ এক ছিল না।

এই প্যাচে:
1. প্রথমে প্রশ্নের resolved language-এর published solution নেওয়া হয়।
2. সেটি না থাকলে অন্য published solution language fallback হয় (প্রথমে EN, তারপর BN, তারপর অন্য ভাষা)।
3. Legacy `solution.published_version_id`-কেও published fallback হিসেবে গ্রহণ করা হয়।
4. কোনো অবস্থাতেই `current_version_id` বা DRAFT version ছাত্রকে দেখানো হয় না।

**গুরুত্বপূর্ণ:** কোনো প্রশ্নের solution যদি কোনো ভাষাতেই PUBLISHED না থাকে, তাহলে এই প্যাচ ইচ্ছাকৃতভাবে draft solution প্রকাশ করবে না। Admin workflow-তে solution-টি review/approve/publish করতে হবে। API route ইতিমধ্যে আছে: `POST /api/v1/admin/catalog/questions/{questionId}/solution/workflow` (body-তে `targetStatus` ব্যবহার করতে হবে; `SUBMITTED` → `APPROVED` → `PUBLISHED`)। বর্তমান Admin UI-তে solution workflow action দৃশ্যমান নয়—এটি ওয়েব/Admin কাজের অংশ।

Staging database-এ publication অবস্থা যাচাইয়ের query:

```sql
select s.status,
       count(*) as solution_count,
       count(s.published_version_id) as legacy_published_pointer_count,
       count(*) filter (where exists (
           select 1 from solution_language_state sls
           where sls.solution_id=s.id and sls.published_version_id is not null
       )) as language_published_count
from solution s
group by s.status
order by s.status;

select sls.status, sls.language_code, count(*) as versions
from solution_language_state sls
group by sls.status, sls.language_code
order by sls.status, sls.language_code;
```

প্রথম query-তে `DRAFT` solution বেশি হলে Admin publication workflow ছাড়া Android একা সেই answer দেখাতে পারবে না।

## Search ও performance

- Search-এর language filter `All` হলে published language-state থেকে version নির্বাচন করা হতো না; শুধু legacy pointer-এর ওপর নির্ভর করত। Search query-তে এখন published language-state-এর যেকোনো ভাষা থেকে একটি প্রকাশিত version বেছে নেওয়া হয়।
- Chapter content তৈরির সময় প্রতিটি প্রশ্নের জন্য আলাদা করে পূর্ণ question detail, MCQ, media ও solution query চলত। এতে chapter-এ প্রশ্ন বেশি হলে N+1 query pattern তৈরি হতো। এখন chapter list/practice response-এর জন্য প্রশ্নগুলোর lightweight preview এক batch query-তে আনা হয়; পূর্ণ detail, media ও solution কেবল প্রশ্ন খোলার সময় detail endpoint থেকে আসে।
- এই পরিবর্তন query সংখ্যা কমানোর উদ্দেশ্যে করা হয়েছে; বাস্তব latency/DB query count staging-এ মাপতে হবে।

## Help & Support configuration

Support screen এবং Profile থেকে navigation যোগ হয়েছে। Release-এর আগে `android/app/src/main/res/values/strings.xml`-এ নিচের resource-গুলোতে আসল ও যাচাইকৃত তথ্য বসাতে হবে:

- `support_email`
- `support_whatsapp_group_url`
- `support_facebook_page_url`
- `support_website_url`
- `privacy_policy_url`
- `terms_url`

এগুলো blank থাকলে সংশ্লিষ্ট button লুকানো থাকবে। কোনো placeholder বা কাল্পনিক URL দেওয়া হয়নি।

## Release-এর আগে বাধ্যতামূলক Policy কাজ

1. Public HTTPS Privacy Policy page তৈরি ও Play Console-এ একই URL দেওয়া।
2. Privacy Policy-তে account/profile, email/phone (যদি সংগ্রহ হয়), device/session identifier, analytics events, uploaded media/avatar, offline files, retention, deletion, processors এবং contact details স্পষ্ট করা।
3. Terms of Service-এ content licence, paid access duration, offline expiry, refund/cancellation, account suspension, acceptable use ও support process লেখা।
4. Play Console-এর Data safety form বাস্তব SDK/API/data-flow অনুযায়ী পূরণ করা।
5. Account তৈরি করা যায় বলে account deletion request-এর কার্যকর in-app/web path ও backend deletion process তৈরি/পরীক্ষা করা।
6. Login/registration-এর আগে privacy/terms notice দেখানো এবং প্রয়োজনীয় সম্মতি/acknowledgement সংরক্ষণ করা। আইনগতভাবে বাধ্যতামূলক consent ছাড়া অপ্রয়োজনীয় checkbox জোর করে নেওয়া যাবে না।
7. Target audience, child-safety/age declarations, ads declaration (যদি ads থাকে), content rating, app access instructions এবং support contact Play Console-এ সম্পূর্ণ করা।
8. বর্তমান Android manifest-এ runtime permission হিসেবে camera/location/contacts/storage/notification permission চাওয়া হচ্ছে না; শুধু INTERNET ও ACCESS_NETWORK_STATE আছে। ভবিষ্যতে কোনো sensitive permission লাগলে feature-triggered, contextual disclosure-এর পরেই চাইতে হবে। অপ্রয়োজনীয় permission যোগ করা যাবে না।
9. এই অ্যাপে account registration আছে, তাই Google Play policy অনুযায়ী account deletion request-এর in-app path এবং বাইরে থেকে ব্যবহারযোগ্য web deletion URL—দুটিই বাস্তবায়ন করতে হবে। শুধু logout বা account freeze যথেষ্ট নয়; অনুমোদিত retention exception ছাড়া সংশ্লিষ্ট user data delete করতে হবে।
10. Release build-এ `-PHSC_API_BASE_URL=https://.../api/v1/` দিয়ে production HTTPS API base URL দিতে হবে; URL না দিলে/HTTP হলে release task fail করবে। Debug build-এ local HTTP চালানো যায়। valid signing config, backup rules, network security, Play App Signing ও account deletion flow যাচাই করতে হবে।

## Website-এ পরবর্তী ধাপে যা থাকবে

1. Responsive public site: Home, subjects/catalog, plans, FAQ, contact, privacy policy, terms, refund policy।
2. Authenticated account area: profile, purchase history, active entitlement, invoices/receipts, refund/support request।
3. Secure checkout: server-side order creation, payment-provider redirect, signed callback/webhook verification, idempotency, duplicate callback protection, payment reconciliation।
4. Payment success শুধুমাত্র provider verification-এর পর entitlement grant করবে; browser return URL-কে payment proof ধরা যাবে না।
5. একই user account ও backend entitlement Android app-এ ব্যবহার হবে। ওয়েবসাইটে কেনা হলে app-এ একই account দিয়ে login করলেই access পাওয়া যাবে।
6. Offline download entitlement-এর মেয়াদ, device binding, revocation এবং expiry server থেকে enforce করতে হবে।
7. Admin-এ plan/product management, transaction reconciliation, refund, entitlement override/audit এবং support ticket tools।
8. SEO, accessibility, responsive layout, HTTPS, rate limiting, CSRF/session security, privacy-safe analytics, backup ও monitoring।

## Verification note

এই source bundle-এর build environment-এ Gradle wrapper distribution download করা যায়নি (network DNS unavailable), এবং Maven executable-ও ছিল না। তাই Android Gradle test/build ও Backend Maven compile এই প্যাচ তৈরির পরিবেশে সম্পন্ন করা যায়নি। Production-এ প্রয়োগের আগে CI বা internet-enabled staging environment-এ build, migration, API integration test এবং Play internal testing বাধ্যতামূলক।
