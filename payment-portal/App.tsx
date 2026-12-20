import { useCallback, useEffect, useMemo, useState } from "react";

type Channel = {
  id: string;
  method: string;
  accountNumber: string;
  paymentType: string;
  instruction: string;
  active: boolean;
  sortOrder: number;
};
type Detail = {
  orderId: string;
  orderCode: string;
  referenceCode: string | null;
  planName: string;
  amountMinor: number;
  currency: string;
  status: string;
  source: string;
  paymentMethod: string | null;
  senderMobile: string | null;
  transactionId: string | null;
  appliedAt: string | null;
  reviewedAt: string | null;
  rejectionReason: string | null;
  adminMessage: string | null;
  entitlementStatus: string;
  expiresAt: string | null;
  resubmissionAllowed: boolean;
  planId: string;
};

type Portal = {
  referenceCode: string | null;
  status: "NEW" | "PENDING" | "APPROVED" | "REJECTED";
  planName: string;
  expectedAmountMinor: number;
  currency: string;
  durationDays: number;
  accessStatus: string;
  expiresAt: string | null;
  senderMobile: string | null;
  transactionId: string | null;
  appliedAt: string | null;
  reviewedAt: string | null;
  rejectionReason: string | null;
  adminMessage: string | null;
  supportWhatsappUrl: string | null;
  channels: Channel[];
};

const API = (
  import.meta.env.VITE_API_BASE_URL || "http://localhost:8080/api/v1"
).replace(/\/$/, "");
const params = new URLSearchParams(window.location.search);
const token = params.get("token");
const detailToken = params.get("detail");

async function api<T>(path: string, init?: RequestInit): Promise<T> {
  const r = await fetch(`${API}${path}`, {
    ...init,
    headers: { "Content-Type": "application/json", ...(init?.headers || {}) },
  });
  const body = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(body.message || body.error || (localStorage.getItem("hsc_language") === "en" ? "Request failed" : "অনুরোধটি সম্পন্ন করা যায়নি"));
  return body as T;
}

const money = (minor: number, currency: string) =>
  `${currency === "BDT" ? "৳" : currency + " "}${(minor / 100).toFixed(2)}`;

function App() {
  const [language, setLanguage] = useState<"bn" | "en">(() =>
    localStorage.getItem("hsc_language") === "en" ? "en" : "bn",
  );
  const bn = language === "bn";
  const t = (en: string, bnText: string) => (bn ? bnText : en);
  useEffect(() => { localStorage.setItem("hsc_language", language); document.documentElement.lang = language; }, [language]);
  const toggleLanguage = () => setLanguage((current) => current === "bn" ? "en" : "bn");
  const [data, setData] = useState<Portal | null>(null);
  const [detail, setDetail] = useState<Detail | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [method, setMethod] = useState("");
  const [sender, setSender] = useState("");
  const [trx, setTrx] = useState("");
  const [saving, setSaving] = useState(false);
  const [submitted, setSubmitted] = useState(false);

  const loadDetail = useCallback(async () => {
    if (!detailToken) return;
    try {
      setDetail(await api<Detail>(`/payment-detail/${encodeURIComponent(detailToken)}`));
      setError("");
    } catch (e) {
      setError(e instanceof Error ? e.message : (bn ? "লেনদেনের তথ্য লোড করা যায়নি।" : "Unable to load transaction details."));
    } finally {
      setLoading(false);
    }
  }, [bn]);

  const load = useCallback(async () => {
    if (!token) {
      setError(
        (bn ? "পেমেন্ট লিংকটি অসম্পূর্ণ। অ্যাপ থেকে আবার Buy / Unlock নির্বাচন করুন।" : "This payment link is incomplete. Please open Buy / Unlock again from the app."),
      );
      setLoading(false);
      return;
    }
    try {
      setData(
        await api<Portal>(`/payment-portal/${encodeURIComponent(token)}`),
      );
      setError("");
    } catch (e) {
      setError(
        e instanceof Error ? e.message : (bn ? "পেমেন্টের তথ্য লোড করা যায়নি।" : "Unable to load payment details."),
      );
    } finally {
      setLoading(false);
    }
  }, [bn]);

  useEffect(() => {
    if (detailToken) loadDetail(); else load();
  }, [detailToken, load, loadDetail]);

  useEffect(() => {
    if (!data || data.status !== "PENDING") return;
    const id = window.setInterval(load, 10000);
    return () => window.clearInterval(id);
  }, [data, load]);

  const channels = useMemo(() => data?.channels ?? [], [data]);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    if (!token) return;
    setSaving(true);
    setError("");
    try {
      const result = await api<Portal>(
        `/payment-portal/${encodeURIComponent(token)}/submit`,
        {
          method: "POST",
          body: JSON.stringify({
            paymentMethod: method,
            senderMobile: sender.replace(/\s+/g, ""),
            transactionId: trx.trim().toUpperCase().replace(/\s+/g, ""),
          }),
        },
      );
      setData(result);
      setSubmitted(true);
    } catch (e) {
      setError(e instanceof Error ? e.message : (bn ? "পেমেন্ট জমা দেওয়া যায়নি।" : "Could not submit payment."));
    } finally {
      setSaving(false);
    }
  }

  if (detail) {
    const detailStatus = detail.status.toUpperCase();
    const badgeClass = detailStatus === "APPROVED" ? "approved" : detailStatus === "PENDING" ? "pending" : "rejected";
    return (
      <Shell language={language} onToggleLanguage={toggleLanguage}>
        <div className="hero">
          <span className="eyebrow">HSC ACADEMIC SOLUTION</span>
          <h1>{t("Transaction details", "লেনদেনের বিস্তারিত")}</h1>
          <p>{t("Secure, read-only status information for your payment record.", "আপনার পেমেন্টের নিরাপদ ও শুধু-পাঠযোগ্য তথ্য।")}</p>
        </div>
        <section className="status-card">
          <span className={`status-badge ${badgeClass}`}>{detailStatus}</span>
          <h1>{detail.planName}</h1>
          <p>{detail.adminMessage || (detailStatus === "REJECTED" ? t("This payment request was rejected.", "পেমেন্ট অনুরোধটি বাতিল হয়েছে।") : detailStatus === "EXPIRED" ? t("The approved validity period has ended.", "অনুমোদিত মেয়াদ শেষ হয়েছে।") : detailStatus === "PENDING" ? t("This payment is still under review.", "পেমেন্ট যাচাই করা হচ্ছে।") : t("Payment status details are shown below.", "পেমেন্টের বিস্তারিত নিচে দেখানো হলো।") )}</p>
          <div className="details">
            <div><span>{t("Reference", "রেফারেন্স")}</span><b>{detail.referenceCode || detail.orderCode}</b></div>
            <div><span>{t("Amount", "পরিমাণ")}</span><b>{money(detail.amountMinor, detail.currency)}</b></div>
            <div><span>{t("Payment method", "পেমেন্ট পদ্ধতি")}</span><b>{detail.paymentMethod || detail.source}</b></div>
            <div><span>{t("Transaction ID", "ট্রানজ্যাকশন আইডি")}</span><b>{detail.transactionId || t("Not available", "পাওয়া যায়নি")}</b></div>
            <div><span>{t("Applied", "জমা হয়েছে")}</span><b>{detail.appliedAt || "—"}</b></div>
            <div><span>{t("Reviewed", "যাচাই হয়েছে")}</span><b>{detail.reviewedAt || "—"}</b></div>
            <div><span>{t("Access", "অ্যাক্সেস")}</span><b>{detail.entitlementStatus}</b></div>
            <div><span>{t("Validity", "মেয়াদ")}</span><b>{detail.expiresAt || "—"}</b></div>
            <div><span>{t("Resubmission", "পুনরায় জমা")}</span><b>{detail.resubmissionAllowed ? t("Allowed", "অনুমোদিত") : t("Not currently allowed", "এখন অনুমোদিত নয়")}</b></div>
          </div>
          {detail.rejectionReason && <div className="rejected"><strong>{t("Rejection reason", "বাতিলের কারণ")}</strong><p>{detail.rejectionReason}</p></div>}
          {detail.resubmissionAllowed && <div className="warning">{t("You may start a new payment for this plan from the app. A new payment is only accepted when there is no active entitlement or pending request.", "অ্যাপ থেকে এই প্ল্যানের জন্য নতুন পেমেন্ট শুরু করতে পারেন। সক্রিয় অ্যাক্সেস বা Pending অনুরোধ না থাকলেই নতুন পেমেন্ট গ্রহণ করা হবে।")}</div>}
          <div className="actions"><a className="button" href="hscsolution://payment-result">{t("Return to app", "অ্যাপে ফিরে যান")}</a></div>
        </section>
      </Shell>
    );
  }

  if (loading)
    return (
      <Shell language={language} onToggleLanguage={toggleLanguage}>
        <div className="state">
          <div className="spinner" />
          {t("Loading secure payment details…", "নিরাপদ পেমেন্টের তথ্য লোড হচ্ছে…")}
        </div>
      </Shell>
    );
  if (error && !data)
    return (
      <Shell language={language} onToggleLanguage={toggleLanguage}>
        <div className="state error">
          <h2>{detailToken ? t("Transaction details unavailable", "লেনদেনের তথ্য পাওয়া যাচ্ছে না") : t("Payment portal unavailable", "পেমেন্ট পোর্টাল পাওয়া যাচ্ছে না")}</h2>
          <p>{error}</p>
          <button onClick={detailToken ? loadDetail : load}>{t("Try again", "আবার চেষ্টা করুন")}</button>
        </div>
      </Shell>
    );

  if (!data) return null;
  if (data.status === "APPROVED" || data.accessStatus === "ACTIVE") {
    return (
      <Shell language={language} onToggleLanguage={toggleLanguage}>
        <StatusCard
          title={t("Access Active", "অ্যাক্সেস চালু")}
          text={t("Your payment has been verified and the package is now unlocked.", "আপনার পেমেন্ট যাচাই হয়েছে এবং প্যাকেজ আনলক করা হয়েছে।")}
          badge="APPROVED"
          data={data}
          bn={bn}
        >
          <a className="button" href="hscsolution://payment-result">
            {t("Return to app", "অ্যাপে ফিরে যান")}
          </a>
        </StatusCard>
      </Shell>
    );
  }
  if (data.status === "PENDING") {
    return (
      <Shell language={language} onToggleLanguage={toggleLanguage}>
        <StatusCard
          title={t("Payment under review", "পেমেন্ট যাচাইাধীন")}
          text={t("Confirmation usually takes 1–2 hours. You can leave this page open; the status refreshes automatically.", "সাধারণত ১–২ ঘণ্টার মধ্যে যাচাই হয়। পেজটি খোলা রাখতে পারেন; স্ট্যাটাস নিজে থেকে আপডেট হবে।")}
          badge="PENDING"
          data={data}
          bn={bn}
        >
          {data.supportWhatsappUrl && (
            <a
              className="secondary"
              href={data.supportWhatsappUrl}
              target="_blank"
              rel="noreferrer"
            >
              {t("Contact Support / WhatsApp", "সাপোর্ট / WhatsApp")}
            </a>
          )}
        </StatusCard>
      </Shell>
    );
  }

  return (
    <Shell language={language} onToggleLanguage={toggleLanguage}>
      <header className="hero">
        <span className="eyebrow">HSC ACADEMIC SOLUTION</span>
        <h1>{t("Unlock your package", "আপনার প্যাকেজ আনলক করুন")}</h1>
        <p>
          {t("Complete the local MFS payment and submit the TrxID for manual verification.", "নির্দেশনা অনুযায়ী MFS পেমেন্ট করে TrxID ম্যানুয়াল যাচাইয়ের জন্য জমা দিন।")}
        </p>
      </header>

      {error && <div className="alert">{error}</div>}
      {submitted && (
        <div className="success">
          {t("Submitted successfully. Reference:", "সফলভাবে জমা হয়েছে। রেফারেন্স:")} <b>{data.referenceCode}</b>
        </div>
      )}

      <section className="card summary">
        <div>
          <span>{t("Package", "প্যাকেজ")}</span>
          <strong>{data.planName}</strong>
        </div>
        <div>
          <span>{t("Amount", "পরিমাণ")}</span>
          <strong>{money(data.expectedAmountMinor, data.currency)}</strong>
        </div>
        <div>
          <span>{t("Validity", "মেয়াদ")}</span>
          <strong>{data.durationDays} {t("days", "দিন")}</strong>
        </div>
      </section>

      <section className="card">
        <h2>{t("1. Make payment", "১. পেমেন্ট করুন")}</h2>
        <div className="channels">
          {channels.map((c) => (
            <ChannelCard key={c.id} c={c} bn={bn} />
          ))}
        </div>
        {channels.length === 0 && (
          <div className="warning">
            {t("Payment instructions are not configured yet. Please contact support.", "পেমেন্ট নির্দেশনা এখনো সেট করা হয়নি। সাপোর্টে যোগাযোগ করুন।")}
          </div>
        )}
      </section>

      {data.status === "REJECTED" && (
        <div className="rejected">
          <strong>{t("Previous request was rejected.", "আগের পেমেন্ট অনুরোধটি বাতিল হয়েছে।")}</strong>
          <p>
            {data.rejectionReason ||
              data.adminMessage ||
              t("Please review your payment details and submit again.", "পেমেন্টের তথ্য যাচাই করে আবার জমা দিন।")}
          </p>
        </div>
      )}

      <section className="card">
        <h2>{t("2. Submit payment details", "২. পেমেন্টের তথ্য জমা দিন")}</h2>
        <form onSubmit={submit}>
          <label>
            {t("Payment method", "পেমেন্ট পদ্ধতি")}
            <select
              value={method}
              onChange={(e) => setMethod(e.target.value)}
              required
            >
              <option value="">{t("Select method", "পদ্ধতি নির্বাচন করুন")}</option>
              {channels.map((c) => (
                <option key={c.id} value={c.method}>
                  {c.method}
                </option>
              ))}
            </select>
          </label>
          <label>
            {t("Sender mobile number", "প্রেরকের মোবাইল নম্বর")}
            <input
              inputMode="numeric"
              maxLength={11}
              placeholder="01XXXXXXXXX"
              value={sender}
              onChange={(e) =>
                setSender(e.target.value.replace(/\D/g, "").slice(0, 11))
              }
              required
            />
            <small>
              {t("Use the mobile number from which you sent the payment.", "যে নম্বর থেকে পেমেন্ট পাঠিয়েছেন সেটি লিখুন।")}
            </small>
          </label>
          <label>
            {t("Transaction ID (TrxID)", "ট্রানজ্যাকশন আইডি (TrxID)")}
            <input
              placeholder="e.g. 8A7B6C5D"
              value={trx}
              onChange={(e) => setTrx(e.target.value.toUpperCase())}
              required
            />
          </label>
          <button disabled={saving || channels.length === 0}>
            {saving ? t("Submitting…", "জমা হচ্ছে…") : t("Submit for verification", "যাচাইয়ের জন্য জমা দিন")}
          </button>
        </form>
      </section>

      <footer>
        {t("Manual verification normally takes 1–2 hours. Keep your TrxID for reference.", "ম্যানুয়াল যাচাইয়ে সাধারণত ১–২ ঘণ্টা লাগে। রেফারেন্সের জন্য TrxID সংরক্ষণ করুন।")}
      </footer>
    </Shell>
  );
}

function ChannelCard({ c, bn }: { c: Channel; bn: boolean }) {
  const copy = async () => {
    await navigator.clipboard?.writeText(c.accountNumber);
  };
  return (
    <div className="channel">
      <div>
        <b>{c.method}</b>
        <span>{c.paymentType}</span>
      </div>
      <div className="number">
        {c.accountNumber}
        <button type="button" onClick={copy}>
          {bn ? "কপি" : "Copy"}
        </button>
      </div>
      <p>{c.instruction}</p>
    </div>
  );
}

function StatusCard({
  title, text, badge, data, children, bn,
}: { title: string; text: string; badge: string; data: Portal; children: React.ReactNode; bn: boolean; }) {
  return (
      <div className="status-card">
        <div className={`status-badge ${badge.toLowerCase()}`}>{badge}</div>
        <h1>{title}</h1>
        <p>{text}</p>
        {data.referenceCode && (
          <div className="details">
            <div>
              <span>{bn ? "রেফারেন্স আইডি" : "Reference ID"}</span>
              <b>{data.referenceCode}</b>
            </div>
            {data.transactionId && (
              <div>
                <span>{bn ? "TrxID" : "TrxID"}</span>
                <b>{data.transactionId}</b>
              </div>
            )}
            {data.expiresAt && (
              <div>
                <span>{bn ? "মেয়াদ শেষ" : "Valid until"}</span>
                <b>{new Date(data.expiresAt).toLocaleString()}</b>
              </div>
            )}
          </div>
        )}
        <div className="actions">{children}</div>
      </div>
  );
}
function Shell({ children, language, onToggleLanguage }: { children: React.ReactNode; language: "bn" | "en"; onToggleLanguage: () => void }) {
  return (
    <main className="page">
      <div className="wrap"><div className="portal-language"><span>HSC ACADEMIC SOLUTION</span><button type="button" onClick={onToggleLanguage}>{language === "bn" ? "English" : "বাংলা"}</button></div>{children}</div>
    </main>
  );
}
export default App;
