import { useEffect, useMemo, useState } from "react";
import {
  analyticsDashboard,
  refreshAnalytics,
  type AnalyticsDashboard,
  type AnalyticsMetric,
} from "../api/analytics";

const today = () => new Date().toISOString().slice(0, 10);
const daysAgo = (n: number) => {
  const d = new Date();
  d.setDate(d.getDate() - n);
  return d.toISOString().slice(0, 10);
};
const count = (rows: AnalyticsMetric[]) =>
  rows.reduce((s, r) => s + Number(r.count || 0), 0);
const moneyish = (n: number) => n.toLocaleString();

export default function AnalyticsPage() {
  const [from, setFrom] = useState(daysAgo(29));
  const [to, setTo] = useState(today());
  const [data, setData] = useState<AnalyticsDashboard | null>(null);
  const [loading, setLoading] = useState(false);
  const [msg, setMsg] = useState("");
  const load = () => {
    setLoading(true);
    analyticsDashboard(from, to)
      .then(setData)
      .catch((e) =>
        setMsg(e instanceof Error ? e.message : "Failed to load analytics"),
      )
      .finally(() => setLoading(false));
  };
  useEffect(load, []);
  const totals = useMemo(
    () => ({
      reads: count(data?.contentUsage ?? []),
      search: count(data?.searchGaps ?? []),
      ok: count(
        (data?.downloads ?? []).filter(
          (x) => x.dimensionValue === "DOWNLOAD_COMPLETED",
        ),
      ),
      failed: count(
        (data?.downloads ?? []).filter(
          (x) => x.dimensionValue === "DOWNLOAD_FAILED",
        ),
      ),
      imports: count(data?.imports ?? []),
    }),
    [data],
  );
  return (
    <div className="analytics-page">
      <style>{css}</style>
      <header className="analytics-head">
        <div>
          <span className="eyebrow">INSIGHTS</span>
          <h1>Product analytics</h1>
          <p>
            Aggregated product health only. No precise location or
            infrastructure logs.
          </p>
        </div>
        <div className="analytics-actions">
          <input
            type="date"
            value={from}
            onChange={(e) => setFrom(e.target.value)}
          />
          <span>to</span>
          <input
            type="date"
            value={to}
            onChange={(e) => setTo(e.target.value)}
          />
          <button onClick={load} disabled={loading}>
            {loading ? "Loading…" : "Refresh"}
          </button>
          <button
            className="secondary"
            onClick={async () => {
              await refreshAnalytics();
              setMsg("Daily aggregates refreshed.");
              load();
            }}
          >
            Rebuild aggregates
          </button>
        </div>
      </header>
      {msg && (
        <div className="notice">
          {msg}
          <button onClick={() => setMsg("")}>×</button>
        </div>
      )}
      <section className="cards">
        <Card label="Chapter reads" value={totals.reads} />
        <Card label="No-result searches" value={totals.search} />
        <Card label="Downloads completed" value={totals.ok} />
        <Card label="Downloads failed" value={totals.failed} />
        <Card label="Import outcomes" value={totals.imports} />
      </section>
      <Panel title="Search gaps">
        <Table rows={data?.searchGaps ?? []} valueLabel="Search term" />
      </Panel>
      <Panel title="Content usage">
        <Table rows={data?.contentUsage ?? []} valueLabel="Chapter" />
      </Panel>
      <div className="grid">
        <Panel title="Downloads">
          <Table rows={data?.downloads ?? []} valueLabel="Result" />
        </Panel>
        <Panel title="Import quality">
          <Table rows={data?.imports ?? []} valueLabel="Status" />
        </Panel>
      </div>
      <Panel title="Subscription funnel">
        <Table rows={data?.subscriptionFunnel ?? []} valueLabel="Stage" />
      </Panel>
      <Panel title="Payment outcomes">
        <Table rows={data?.paymentOutcomes ?? []} valueLabel="Status" />
      </Panel>
    </div>
  );
}
function Card({ label, value }: { label: string; value: number }) {
  return (
    <div className="card">
      <span>{label}</span>
      <strong>{moneyish(value)}</strong>
    </div>
  );
}
function Panel({
  title,
  children,
}: {
  title: string;
  children: React.ReactNode;
}) {
  return (
    <section className="panel">
      <div className="panel-head">
        <h2>{title}</h2>
      </div>
      {children}
    </section>
  );
}
function Table({
  rows,
  valueLabel,
}: {
  rows: AnalyticsMetric[];
  valueLabel: string;
}) {
  if (!rows.length)
    return <div className="empty">No aggregate data for this period.</div>;
  return (
    <div className="table">
      <div className="tr th">
        <span>Date</span>
        <span>{valueLabel}</span>
        <span>Count</span>
      </div>
      {rows.slice(0, 25).map((r, i) => (
        <div
          className="tr"
          key={`${r.date}-${r.eventName}-${r.dimensionValue}-${i}`}
        >
          <span>{r.date}</span>
          <span>{r.dimensionValue}</span>
          <strong>{r.count}</strong>
        </div>
      ))}
    </div>
  );
}
const css = `.analytics-page{max-width:1400px;margin:0 auto}.analytics-head{display:flex;justify-content:space-between;gap:24px;align-items:flex-end;margin-bottom:24px}.analytics-head h1{margin:4px 0;font-size:32px}.analytics-head p{margin:0;color:#6b7280}.analytics-actions{display:flex;align-items:center;gap:8px;flex-wrap:wrap}.analytics-actions input,.analytics-actions button{border:1px solid #d9e1ea;border-radius:10px;padding:9px 12px;background:#fff}.analytics-actions button{background:#123c8c;color:#fff;font-weight:600;cursor:pointer}.analytics-actions .secondary{background:#fff;color:#123c8c}.notice{margin:12px 0;padding:12px 16px;border-radius:12px;background:#eaf8f4;color:#125d50}.notice button{float:right;border:0;background:none}.cards{display:grid;grid-template-columns:repeat(5,1fr);gap:14px;margin-bottom:20px}.card{background:#fff;border:1px solid #e4eaf1;border-radius:16px;padding:18px;box-shadow:0 6px 24px rgba(20,40,70,.05)}.card span{display:block;color:#6b7280;font-size:13px}.card strong{display:block;font-size:27px;margin-top:7px}.panel{background:#fff;border:1px solid #e4eaf1;border-radius:16px;padding:18px;margin-bottom:18px}.panel-head h2{font-size:18px;margin:0 0 12px}.grid{display:grid;grid-template-columns:1fr 1fr;gap:18px}.table{border-top:1px solid #edf1f5}.tr{display:grid;grid-template-columns:150px 1fr 100px;gap:12px;padding:11px 8px;border-bottom:1px solid #edf1f5;font-size:14px}.th{font-weight:700;color:#6b7280}.empty{padding:24px;color:#6b7280}@media(max-width:900px){.analytics-head{display:block}.analytics-actions{margin-top:16px}.cards{grid-template-columns:repeat(2,1fr)}.grid{grid-template-columns:1fr}}`;
