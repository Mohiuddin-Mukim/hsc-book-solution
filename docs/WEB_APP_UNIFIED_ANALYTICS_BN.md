# Web + Mobile Unified Analytics (বাংলা নির্দেশিকা)

## কী পরিবর্তন হয়েছে
- Student Website-এ global analytics tracker যুক্ত হয়েছে। এটি route view, link/button interactions, chapter/block/question views, search no-result, checkout funnel এবং session duration/active duration পাঠায়।
- Web tracker `clientPlatform=WEB` পাঠায়; Android app-এর বিদ্যমান platform metadata অপরিবর্তিত থাকে।
- Batch ingestion authenticated এবং anonymous visitor উভয়কেই গ্রহণ করে। Authenticated event `user_id`-এর সঙ্গে যুক্ত হয়; anonymous event-এ user_id NULL থাকে এবং visitor/session ID properties-এ pseudonymous identifier হিসেবে থাকে।
- Backend-এ session_id, session_duration_ms ও active_duration_ms সংরক্ষিত হয়।
- Admin Analytics-এ platform share, daily Web-vs-App screen-view trend, average session duration, active time এবং cross-platform signed-in users দেখা যায়।

## Deploy
1. Backend-এ Flyway V28 migration deploy করুন।
2. `security.cors-origins`-এ Student Website origin আছে নিশ্চিত করুন।
3. Backend-এ `/api/v1/analytics/events/batch` POST endpoint anonymous batch গ্রহণ করবে; Admin dashboard endpoints আগের মতো `PERM_ANALYTICS_READ`-protected।
4. Student Website build/deploy করুন। `NEXT_PUBLIC_API_BASE_URL` সঠিক Backend base URL হতে হবে।
5. Admin build/deploy করুন।

## Tracking semantics
- `SCREEN_VIEW`: route change হলে পাঠানো হয়; query string এবং raw page content পাঠানো হয় না।
- `WEB_INTERACTION`: link, button ও role=button click track করে; raw text নয়, শুধু control type, route destination এবং optional `data-analytics` feature key পাঠায়।
- `SESSION_START` এবং `SESSION_END`: browser page lifecycle-এ পাঠানো হয়। `pagehide`-এ `fetch(keepalive)` ব্যবহার করা হয়, যাতে সম্ভব হলে Authorization header-সহ user identity বজায় থাকে।
- Active time document visible থাকা সময় থেকে গণনা হয়। Browser crash/force-close হলে `SESSION_END` নাও আসতে পারে; তাই session duration undercount হতে পারে।

## Privacy ও সীমাবদ্ধতা
- Raw click text, query string, IP, email, phone বা precise location analytics properties-এ পাঠানো হয় না।
- Anonymous visitor ID browser localStorage-এ pseudonymous; cookie consent/privacy policy অনুযায়ী retention ও consent প্রয়োগ করুন।
- Cross-platform user count কেবল authenticated events-এর user_id দিয়ে গণনা হয়; anonymous visitor-কে authenticated student-এর সঙ্গে মেলানো হয় না।
- পুরোনো mobile builds যেগুলো `clientPlatform=UNKNOWN` পাঠায়, সেগুলো UNKNOWN হিসেবেই থাকবে; historical platform অনুমান করে backfill করা হয়নি।
- `pagehide` session end best-effort; browser crash/network loss-এর ক্ষেত্রে পূর্ণ session duration নিশ্চিত করা যায় না। Anonymous endpoint শুধু allowlisted Web events গ্রহণ করে এবং global IP rate limit-এর আওতায় থাকে।

## QA checklist
- Anonymous website visitor route change করলে Web screen views তৈরি হচ্ছে।
- Login করা visitor-এর event `user_id`-এর সঙ্গে যুক্ত হচ্ছে।
- `SESSION_END`-এ duration ও active duration সীমার মধ্যে সংরক্ষিত হচ্ছে।
- Android app event-এ platform `ANDROID` (বা app-এর পাঠানো স্বীকৃত platform) থাকছে।
- Admin dashboard platform breakdown ও trend উভয় platform দেখাচ্ছে।
- Cross-platform user count একই authenticated user-এর Web এবং Android event থাকলে বাড়ছে।


## Android client integration note
এই আপলোড করা `combine(5).zip`-এ Android application source directory ছিল না; তাই Android client-এর lifecycle code সরাসরি পরিবর্তন করা হয়নি। Backend বিদ্যমান app event ingest করে এবং `MOBILE`, `MOBILE_APP`, `ANDROID_APP` platform alias-কে `ANDROID` হিসেবে normalize করে। Android session duration chart-এ দেখাতে app থেকে একই batch endpoint-এ `APP_STATE` বা `SESSION_END` event পাঠাতে হবে, properties-এ `clientPlatform: "ANDROID"`, stable `sessionId`, `durationMs` এবং `activeDurationMs` দিতে হবে। Example:

```json
{
  "events": [{
    "id": "2c7a2c2b-6a4c-4b20-9d2d-1f4f0c8b77a1",
    "eventName": "SESSION_END",
    "eventTime": "2026-12-17T06:00:00Z",
    "properties": {
      "clientPlatform": "ANDROID",
      "sessionId": "android-session-unique-id",
      "durationMs": 1800000,
      "activeDurationMs": 1250000,
      "captureMode": "ONLINE"
    }
  }]
}
```

এই payload schema backend-এ সমর্থিত, তবে Android source অনুপস্থিত থাকায় ওই client থেকে event পাঠানো বা device-এ session duration যাচাই করা এই প্যাচের পরীক্ষার আওতায় নেই।
