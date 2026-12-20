# Admin fixes patch (2026-12-13)

এই প্যাচটি `HSC_Academic_Solution_Phase_1` প্রজেক্টের Admin React source-এর নির্দিষ্ট ফাইল আপডেট করে। মূল প্রজেক্টের ফাইলগুলো প্রতিস্থাপন/মার্জ করতে হবে; পুরো প্রজেক্টের ZIP নয়।

## অন্তর্ভুক্ত পরিবর্তন

1. **Question Editor → Block linking**
   - নতুন প্রশ্ন তৈরির সময় Chapter-এর বিদ্যমান Content Block বাছাই করতে হবে, অথবা একই ফর্ম থেকে নতুন Block তৈরি করতে হবে।
   - প্রশ্ন তৈরি হওয়ার পর `QUESTION` content item হিসেবে ওই Block-এ যুক্ত হয়।
   - লিংক ব্যর্থ হলে প্রশ্নের ID ও Chapter Content Builder-এ ম্যানুয়াল লিংক করার নির্দেশ দেখায়। (প্রশ্ন ও content item আলাদা API transaction হওয়ায় মাঝপথে নেটওয়ার্ক ব্যর্থ হলে orphan প্রশ্ন তৈরি হতে পারে; এ ক্ষেত্রে দেখানো ID দিয়ে ম্যানুয়ালি যুক্ত করতে হবে।)
2. **Media Library UX**
   - কোন ID দিতে হবে (Question Version ID বনাম Solution Step ID), কীভাবে upload/attach/reorder/detach করতে হয় তা স্পষ্ট করা হয়েছে।
   - বর্তমান Backend-এ global media asset listing/search API নেই; তাই এই প্যাচ মিথ্যা global search বা bulk cleanup UI যোগ করে না। প্রকৃত scalable asset browser-এর জন্য backend list/search/filter endpoint ও pagination আলাদা করে তৈরি করতে হবে।
3. **MFS instruction preview**
   - Admin editor-এ প্রতিটি newline আলাদা লাইনে student-style preview-তে দেখা যায়।
   - Uploaded project-এ student payment portal UI-এর frontend source নেই; portal URL external/configured। তাই প্রকৃত student-facing page-এ newline render নিশ্চিত করার পরিবর্তন এই ZIP-এ সম্ভব হয়নি। JSON/API instruction string-এ newline অক্ষুণ্ণ থাকে। Student portal source দিলে সেখানে `white-space: pre-line` বা line-wise rendering যোগ করতে হবে।
4. **System Control audit/errors**
   - পরিষ্কার কার্ড/টেবিল-ভিত্তিক লেআউট ও page-size/previous/next pagination যোগ করা হয়েছে।
   - Error status অনুযায়ী নিরাপদ, rule-based diagnosis ও next-step guidance যোগ হয়েছে। এগুলো automatic repair নয়; root cause যাচাইয়ের নির্দেশ।
5. **Audit Log pagination**
   - Filter-পরবর্তী লোড করা রেকর্ডে 10/25/50/100 page size ও navigation যোগ হয়েছে। বর্তমান API request সর্বোচ্চ 300 রেকর্ড ফেরত দেয়; অতএব এটি loaded-result pagination, সম্পূর্ণ database-wide server pagination নয়। পূর্ণ স্কেলেবিলিটির জন্য backend `page/size/total` endpoint প্রয়োজন।
6. **API error dialog**
   - কেন্দ্রীয় Admin API client থেকে HTTP status, backend message, path, correlation ID ও validation details নিয়ে dialog দেখায়; status অনুযায়ী সম্ভাব্য করণীয় দেখায়।
7. **Admin session refresh**
   - Question Authoring ও Media API-কে একই central authenticated fetch/refresh flow-তে আনা হয়েছে। আগের authoring client-এর আলাদা `localhost:8080` default এবং refresh না করার কারণে access token ১৫ মিনিটে expire হলে পুনরায় login লাগতে পারত। এখন একই-origin `/api/v1` default ও silent cookie refresh ব্যবহার করে।

## ইনস্টল

1. বর্তমান প্রজেক্টের backup নিন।
2. ZIP-এর `admin/` directory-র ফাইলগুলো একই relative path-এ merge/replace করুন।
3. `cd admin && npm ci && npm run build && npm test` চালান।
4. Deployment-এ Admin ও Backend একই-site HTTPS origin/proxy-তে থাকছে কি না নিশ্চিত করুন, যাতে `refresh_token` HttpOnly cookie `/api/v1/auth` path-এ পাঠানো যায়। Cross-site deployment হলে backend CORS এবং `SameSite=None; Secure` cookie policy পরিবেশ অনুযায়ী কনফিগার করতে হবে।
5. নতুন প্রশ্ন তৈরির আগে Chapter-এ block থাকা বা নতুন block তৈরির permission থাকা নিশ্চিত করুন।

## যাচাইয়ের সীমাবদ্ধতা

এই রানটাইমে `admin/node_modules` অনুপস্থিত ছিল। `npm ci` network/dependency resolution-এ timeout হওয়ায় TypeScript/Vite build বা Vitest চালিয়ে সফলতা নিশ্চিত করা যায়নি। Backend source API contract পড়ে patch করা হয়েছে, কিন্তু end-to-end DB/browser verification করা হয়নি। Production-এ দেওয়ার আগে staging-এ উপরোক্ত build, automated tests এবং manual smoke test আবশ্যক।
