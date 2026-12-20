import { useEffect, useState } from "react";

type ApiIssue = {
  status?: number;
  message: string;
  correlationId?: string;
  path?: string;
  details?: unknown;
  solution: string;
};

function advice(status?: number) {
  if (status === 400 || status === 422)
    return "ইনপুট যাচাই করুন: প্রয়োজনীয় ফিল্ড, UUID, সংখ্যা ও নির্বাচিত অপশন সঠিক কি না দেখুন।";
  if (status === 401)
    return "সেশন শেষ হয়েছে। আবার লগইন করুন। বারবার হলে API domain, HTTPS এবং refresh-cookie configuration পরীক্ষা করুন।";
  if (status === 403)
    return "আপনার অ্যাকাউন্টে এই কাজের অনুমতি নেই। Super Admin-এর কাছে প্রয়োজনীয় permission যাচাই করতে বলুন।";
  if (status === 404)
    return "রেকর্ডটি মুছে গেছে বা URL/ID ভুল। তালিকা Refresh করে সঠিক রেকর্ড খুলুন।";
  if (status === 409)
    return "অন্য কোনো পরিবর্তনের কারণে conflict হয়েছে। সর্বশেষ ডেটা Reload করে আবার চেষ্টা করুন।";
  if (status && status >= 500)
    return "এটি সার্ভার-সাইড সমস্যা হতে পারে। Correlation ID দিয়ে backend log পরীক্ষা করুন; কারণ নিশ্চিত না করে একই কাজ বারবার করবেন না।";
  return "নেটওয়ার্ক সংযোগ, ইনপুট এবং সংশ্লিষ্ট রেকর্ড যাচাই করে আবার চেষ্টা করুন।";
}

export default function ApiErrorDialog() {
  const [issue, setIssue] = useState<ApiIssue | null>(null);

  useEffect(() => {
    const handler = (event: Event) => {
      const detail = (event as CustomEvent<Omit<ApiIssue, "solution">>).detail;
      setIssue({ ...detail, solution: advice(detail.status) });
    };
    window.addEventListener("hsc-api-error", handler);
    return () => window.removeEventListener("hsc-api-error", handler);
  }, []);

  if (!issue) return null;

  return (
    <div
      className="api-error-backdrop"
      role="presentation"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) setIssue(null);
      }}
    >
      <section
        className="api-error-dialog"
        role="alertdialog"
        aria-modal="true"
        aria-labelledby="api-error-title"
      >
        <div className="api-error-icon">!</div>
        <h2 id="api-error-title">কাজটি সম্পন্ন করা যায়নি</h2>
        <p>{issue.message}</p>
        {issue.status && (
          <small>
            HTTP {issue.status}
            {issue.path ? ` · ${issue.path}` : ""}
          </small>
        )}
        {issue.details != null && (
          <details className="api-error-details">
            <summary>অতিরিক্ত তথ্য</summary>
            <pre>{JSON.stringify(issue.details, null, 2)}</pre>
          </details>
        )}
        <div className="api-error-advice">
          <strong>সম্ভাব্য করণীয়</strong>
          <p>{issue.solution}</p>
        </div>
        {issue.correlationId && (
          <p className="api-error-correlation">
            Reference: <code>{issue.correlationId}</code>
          </p>
        )}
        <button className="primary" onClick={() => setIssue(null)}>
          ঠিক আছে
        </button>
      </section>
    </div>
  );
}