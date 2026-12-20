import { useEffect, useMemo, useState } from "react";
import {
  analyticsDashboard,
  refreshAnalytics,
  financialReport,
  type FinancialReport,
  type AnalyticsDashboard,
  type AnalyticsMetric,
  analyticsEvents,
  type AnalyticsEvent,
  type AnalyticsEventPage,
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
  const [finance,setFinance]=useState<FinancialReport|null>(null);
  const [msg, setMsg] = useState("");
  const [events, setEvents] = useState<AnalyticsEvent[]>([]);
  const [eventPage, setEventPage] = useState<AnalyticsEventPage>({items:[],count:0,page:0,pageSize:25,totalPages:0});
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(25);
  const [studentFilter, setStudentFilter] = useState("");
  const [featureFilter, setFeatureFilter] = useState("");
  const [eventFilter, setEventFilter] = useState("");
  const [offlineFilter, setOfflineFilter] = useState("ALL");
  const [platformFilter, setPlatformFilter] = useState("ALL");
  const loadEvents = async (targetPage = page, targetPageSize = pageSize) => {
    const result = await analyticsEvents({
      from, to, userId: studentFilter.trim() || undefined,
      feature: featureFilter.trim() || undefined, eventName: eventFilter || undefined,
      platform: platformFilter === "ALL" ? undefined : platformFilter,
      offlineOnly: offlineFilter === "ALL" ? undefined : offlineFilter === "OFFLINE",
      page: targetPage, pageSize: targetPageSize,
    });
    setEventPage(result);
    setEvents(result.items ?? []);
    setPage(result.page);
  };
  const load = () => {
    setLoading(true);
    Promise.all([analyticsDashboard(from, to), financialReport(from, to), loadEvents(0, pageSize)])
      .then(([d, f]) => { setData(d); setFinance(f); })
      .catch((e) => setMsg(e instanceof Error ? e.message : "Failed to load analytics"))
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
      <div className="grid analytics-charts">
        <Panel title="Traffic trend — Web vs Mobile App">
          <TrafficChart rows={data?.trafficTrend ?? []} />
        </Panel>
        <Panel title="Platform share">
          <PlatformDonut rows={data?.platformBreakdown ?? []} />
          <p className="muted">Cross-platform signed-in students: <b>{Number(data?.crossPlatformUsers ?? 0).toLocaleString()}</b></p>
        </Panel>
      </div>
      <Panel title="Session duration & engagement">
        <SessionBars rows={data?.sessionMetrics ?? []} />
      </Panel>
      <Panel title="Payment status distribution">
        <StatusBars rows={data?.paymentOutcomes ?? []} />
      </Panel>
      <Panel title="Student activity events">
        <p className="muted">Raw usage events include offline-captured activity after it reaches the server. Offline status describes where the event was captured; Sync received shows when the backend received it.</p>
        <div className="event-filters">
          <input aria-label="Student user ID" placeholder="Student user ID (UUID)" value={studentFilter} onChange={e=>setStudentFilter(e.target.value)} />
          <input aria-label="Feature, screen or chapter" placeholder="Feature / screen / chapter" value={featureFilter} onChange={e=>setFeatureFilter(e.target.value)} />
          <select aria-label="Event type" value={eventFilter} onChange={e=>setEventFilter(e.target.value)}>
            <option value="">All event types</option>
            {["CHAPTER_READ","BLOCK_VIEW","QUESTION_VIEW","QUESTION_DETAIL_VIEW","PRACTICE_ACTIVITY","STUDY_TIME","DOWNLOAD_COMPLETED","DOWNLOAD_FAILED","DOWNLOAD_ACTION","APP_STATE","SCREEN_VIEW"].map(x=><option key={x}>{x}</option>)}
          </select>
          <select aria-label="Platform" value={platformFilter} onChange={e=>setPlatformFilter(e.target.value)}>
            <option value="ALL">All platforms</option><option value="WEB">Web</option><option value="ANDROID">Android App</option><option value="IOS">iOS App</option><option value="UNKNOWN">Unknown</option>
          </select>
          <select aria-label="Capture mode" value={offlineFilter} onChange={e=>setOfflineFilter(e.target.value)}>
            <option value="ALL">Online + offline</option><option value="OFFLINE">Offline-captured</option><option value="ONLINE">Online-captured</option>
          </select>
          <button onClick={() => { setPage(0); setLoading(true); loadEvents(0, pageSize).catch(e=>setMsg(e instanceof Error ? e.message : "Failed to load events")).finally(()=>setLoading(false)); }} disabled={loading}>Apply filters</button>
          <label className="page-size">Rows
            <select aria-label="Rows per page" value={pageSize} onChange={e=>{const size=Number(e.target.value);setPageSize(size);setPage(0);setLoading(true);loadEvents(0,size).catch(err=>setMsg(err instanceof Error?err.message:"Failed to load events")).finally(()=>setLoading(false));}}>
              <option value={10}>10</option><option value={25}>25</option><option value={50}>50</option><option value={100}>100</option>
            </select>
          </label>
        </div>
        <div className="event-page-summary" aria-live="polite">
          Showing {eventPage.count === 0 ? 0 : page * pageSize + 1}–{Math.min((page + 1) * pageSize, eventPage.count)} of {eventPage.count.toLocaleString()} events
        </div>
        {!events.length ? <div className="empty">No matching student activity events.</div> : <div className="table event-table">
          <div className="tr th"><span>Event time</span><span>Student</span><span>Event / feature</span><span>Platform</span><span>Capture / sync</span></div>
          {events.map(e=><div className="tr" key={e.id}>
            <span>{new Date(e.eventTime).toLocaleString()}</span>
            <span>{e.userId || "Anonymous"}</span>
            <span>{e.eventName}<small>{e.featureKey||e.screenName||e.chapterId||"—"}</small></span>
            <span>{e.clientPlatform || "UNKNOWN"}<small>{e.sessionDurationMs ? `${Math.round(e.sessionDurationMs/60000*10)/10} min session` : e.sessionId ? "Session event" : "—"}</small></span>
            <span><b>{e.capturedOffline?"OFFLINE":"ONLINE"}</b><small>Received: {new Date(e.syncReceivedAt).toLocaleString()}</small></span>
          </div>)}
        </div>}
        <nav className="event-pagination" aria-label="Student activity event pages">
          <button type="button" onClick={()=>{setLoading(true);loadEvents(0).catch(e=>setMsg(e instanceof Error?e.message:"Failed to load events")).finally(()=>setLoading(false));}} disabled={loading || page===0}>First</button>
          <button type="button" onClick={()=>{setLoading(true);loadEvents(Math.max(0,page-1)).catch(e=>setMsg(e instanceof Error?e.message:"Failed to load events")).finally(()=>setLoading(false));}} disabled={loading || page===0}>Previous</button>
          <span>Page {eventPage.totalPages===0?0:page+1} of {eventPage.totalPages}</span>
          <button type="button" onClick={()=>{setLoading(true);loadEvents(Math.min(eventPage.totalPages-1,page+1)).catch(e=>setMsg(e instanceof Error?e.message:"Failed to load events")).finally(()=>setLoading(false));}} disabled={loading || page+1>=eventPage.totalPages}>Next</button>
          <button type="button" onClick={()=>{setLoading(true);loadEvents(Math.max(0,eventPage.totalPages-1)).catch(e=>setMsg(e instanceof Error?e.message:"Failed to load events")).finally(()=>setLoading(false));}} disabled={loading || page+1>=eventPage.totalPages}>Last</button>
        </nav>
      </Panel>
      <Panel title="Search gaps">
        <Table rows={data?.searchGaps ?? []} valueLabel="Search term" />
      </Panel>
      <Panel title="Content usage">
        <Table rows={data?.contentUsage ?? []} valueLabel="Chapter" />
      </Panel>
      <div className="grid">
        <Panel title="Downloads">
          <p className="muted">Completed and failed offline downloads from book and chapter content.</p>
          <Table rows={data?.downloads ?? []} valueLabel="Result" />
        </Panel>
        <Panel title="Import quality">
          <p className="muted">Import attempts grouped by status; the value column shows total successful plus rejected rows processed.</p>
          <Table rows={data?.imports ?? []} valueLabel="Status" />
        </Panel>
      </div>
      <Panel title="Subscription funnel">
        <Table rows={data?.subscriptionFunnel ?? []} valueLabel="Stage" />
      </Panel>
      <Panel title="Payment outcomes (transaction source)">
        <p className="muted">This panel is now calculated from customer_order and manual_payment_request, not only app analytics events. Historical orders are included for the selected date range.</p>
        <Table rows={data?.paymentOutcomes ?? []} valueLabel="Payment status" />
      </Panel>
      <Panel title="Revenue & payment performance">
        <section className="cards finance-cards">
          <MoneyCard label="Gross collected" minor={Number(finance?.totals?.gross_revenue_minor??0)} />
          <Card label="Successful orders" value={Number(finance?.totals?.successful_orders??0)} />
          <Card label="Pending orders" value={Number(finance?.totals?.pending_orders??0)} />
          <Card label="Rejected / failed" value={Number(finance?.totals?.unsuccessful_orders??0)} />
          <Card label="Paying users" value={Number(finance?.totals?.paying_users??0)} />
        </section>
        <div className="grid">
          <Panel title="Revenue by plan"><ObjectTable rows={finance?.byPlan??[]} columns={["plan_name","orders","paid_orders","revenue_minor"]}/></Panel>
          <Panel title="Payment method breakdown"><ObjectTable rows={finance?.byMethod??[]} columns={["method","orders","paid_orders","revenue_minor"]}/></Panel>
        </div>
        <Panel title="Daily collected revenue"><ObjectTable rows={finance?.byDay??[]} columns={["date","paid_orders","revenue_minor"]}/></Panel>
      </Panel>
    </div>
  );
}
function TrafficChart({rows}:{rows:AnalyticsMetric[]}) {
  const dates=[...new Set(rows.map(r=>r.date))].sort();
  const platforms=[...new Set(rows.map(r=>r.dimensionValue))];
  if(!dates.length)return <div className="empty">No screen-view events in this period yet.</div>;
  const width=640,height=210,pad=30,max=Math.max(1,...rows.map(r=>Number(r.count)));
  const points=(platform:string)=>dates.map((date,i)=>{const value=Number(rows.find(r=>r.date===date&&r.dimensionValue===platform)?.count??0);return `${pad+(dates.length===1?0:i*(width-pad*2)/(dates.length-1))},${height-pad-(value/max)*(height-pad*2)}`;}).join(" ");
  return <div className="chart-wrap"><svg viewBox={`0 0 ${width} ${height}`} role="img" aria-label="Daily screen views by platform" className="line-chart"><line x1={pad} y1={height-pad} x2={width-pad} y2={height-pad} stroke="currentColor" opacity=".2"/>{platforms.map((platform,i)=><polyline key={platform} points={points(platform)} fill="none" stroke={i===0?"#2563eb":"#0d9488"} strokeWidth="3" strokeLinecap="round" strokeLinejoin="round"/>)}<text x={pad} y={height-7} fontSize="10" fill="currentColor">{dates[0]}</text><text x={width-pad} y={height-7} textAnchor="end" fontSize="10" fill="currentColor">{dates[dates.length-1]}</text></svg><div className="chart-legend">{platforms.map((p,i)=><span key={p}><i style={{background:i===0?"#2563eb":"#0d9488"}}/>{p}</span>)}</div></div>;
}
function PlatformDonut({rows}:{rows:AnalyticsMetric[]}) {
  const values=rows.map(r=>({name:r.dimensionValue,value:Number(r.sum||r.count)})).filter(x=>x.value>0);
  const total=values.reduce((s,x)=>s+x.value,0);
  if(!total)return <div className="empty">No platform visitors recorded yet.</div>;
  let cursor=0;const colors=["#2563eb","#0d9488","#f59e0b","#94a3b8"];
  const segments=values.map((x,i)=>{const start=cursor;const sweep=x.value/total*100;cursor+=sweep;return `${colors[i%colors.length]} ${start}% ${cursor}%`;}).join(",");
  return <div className="donut-layout"><div className="donut" style={{background:`conic-gradient(${segments})`}}><div><b>{total.toLocaleString()}</b><small>visitors</small></div></div><div className="donut-legend">{values.map((x,i)=><div key={x.name}><i style={{background:colors[i%colors.length]}}/><span>{x.name}</span><b>{Math.round(x.value/total*100)}%</b></div>)}</div></div>;
}
function StatusBars({rows}:{rows:AnalyticsMetric[]}) {
  const totals=new Map<string,number>();
  rows.forEach(r=>totals.set(r.dimensionValue,(totals.get(r.dimensionValue)||0)+Number(r.count||0)));
  const values=[...totals.entries()].sort((a,b)=>b[1]-a[1]);
  const max=Math.max(1,...values.map(x=>x[1]));
  if(!values.length)return <div className="empty">No payment outcomes in this period.</div>;
  return <div className="session-bars">{values.map(([name,value])=><div className="status-row" key={name}><b>{name}</b><div className="bar-track"><i style={{width:`${Math.max(2,value/max*100)}%`}}/></div><strong>{value.toLocaleString()}</strong></div>)}</div>;
}
function SessionBars({rows}:{rows:NonNullable<AnalyticsDashboard["sessionMetrics"]>}) {
  if(!rows.length)return <div className="empty">Session duration will appear after website/app sessions send SESSION_END events.</div>;
  const max=Math.max(1,...rows.map(r=>Number(r.averageDurationMs)));
  return <div className="session-bars">{rows.map(r=><div className="session-row" key={r.platform}><div><b>{r.platform}</b><span>{Number(r.sessions).toLocaleString()} sessions · {Number(r.uniqueUsers).toLocaleString()} signed-in users</span></div><div className="bar-track"><i style={{width:`${Math.max(2,Number(r.averageDurationMs)/max*100)}%`}}/></div><strong>{Math.round(Number(r.averageDurationMs)/60000*10)/10} min avg</strong><small>Active {Math.round(Number(r.totalActiveDurationMs)/Math.max(1,Number(r.sessions))/60000*10)/10} min/session</small></div>)}</div>;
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
function MoneyCard({label,minor}:{label:string;minor:number}){return <div className="card"><span>{label}</span><strong>৳ {(minor/100).toLocaleString("en-BD",{minimumFractionDigits:2,maximumFractionDigits:2})}</strong><small>BDT (minor units converted)</small></div>;}
function ObjectTable({rows,columns}:{rows:Array<Record<string,unknown>>;columns:string[]}){if(!rows.length)return <div className="empty">No financial records in this period.</div>;return <div className="table"><div className="tr th">{columns.map(c=><span key={c}>{c.replaceAll("_"," ")}</span>)}</div>{rows.slice(0,40).map((r,i)=><div className="tr" key={i}>{columns.map(c=><span key={c}>{c.endsWith("_minor")?`৳ ${(Number(r[c]??0)/100).toLocaleString("en-BD",{minimumFractionDigits:2,maximumFractionDigits:2})}`:String(r[c]??"—")}</span>)}</div>)}</div>; }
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
        <span>Rows / Value</span>
      </div>
      {rows.slice(0, 25).map((r, i) => (
        <div
          className="tr"
          key={`${r.date}-${r.eventName}-${r.dimensionValue}-${i}`}
        >
          <span>{r.date}</span>
          <span>{r.dimensionValue}</span>
          <strong>{r.count}</strong>
          <span>{r.eventName === "IMPORT_OUTCOME" ? `${r.sum} rows` : r.eventName === "PAYMENT_OUTCOME" ? `৳ ${(Number(r.sum||0)/100).toLocaleString("en-BD",{minimumFractionDigits:2,maximumFractionDigits:2})}` : moneyish(Number(r.sum||0))}</span>
        </div>
      ))}
    </div>
  );
}
const css = `.analytics-page{max-width:1400px;margin:0 auto}.analytics-head{display:flex;justify-content:space-between;gap:24px;align-items:flex-end;margin-bottom:24px}.analytics-head h1{margin:4px 0;font-size:32px}.analytics-head p{margin:0;color:#6b7280}.analytics-actions{display:flex;align-items:center;gap:8px;flex-wrap:wrap}.analytics-actions input,.analytics-actions button{border:1px solid #d9e1ea;border-radius:10px;padding:9px 12px;background:#fff}.analytics-actions button{background:#123c8c;color:#fff;font-weight:600;cursor:pointer}.analytics-actions .secondary{background:#fff;color:#123c8c}.notice{margin:12px 0;padding:12px 16px;border-radius:12px;background:#eaf8f4;color:#125d50}.notice button{float:right;border:0;background:none}.cards{display:grid;grid-template-columns:repeat(5,1fr);gap:14px;margin-bottom:20px}.finance-cards{margin-top:12px}.card{background:#fff;border:1px solid #e4eaf1;border-radius:16px;padding:18px;box-shadow:0 6px 24px rgba(20,40,70,.05)}.card span{display:block;color:#6b7280;font-size:13px}.card strong{display:block;font-size:27px;margin-top:7px}.panel{background:#fff;border:1px solid #e4eaf1;border-radius:16px;padding:18px;margin-bottom:18px}.panel-head h2{font-size:18px;margin:0 0 12px}.grid{display:grid;grid-template-columns:1fr 1fr;gap:18px}.table{border-top:1px solid #edf1f5}.tr{display:grid;grid-template-columns:150px 1fr 100px 140px;gap:12px;padding:11px 8px;border-bottom:1px solid #edf1f5;font-size:14px}.th{font-weight:700;color:#6b7280}.empty{padding:24px;color:#6b7280}.event-filters{display:flex;gap:8px;flex-wrap:wrap;margin:12px 0}.event-filters input,.event-filters select{border:1px solid #d9e1ea;border-radius:9px;padding:9px;min-width:150px}.event-filters button{border:0;border-radius:9px;padding:9px 14px;background:#123c8c;color:white}.event-table .tr{grid-template-columns:1.1fr 1fr 1.1fr .7fr 1.2fr}.event-table small{display:block;color:#6b7280;margin-top:4px;font-size:11px}.chart-wrap{width:100%;min-width:0}.line-chart{width:100%;height:auto;max-height:240px;overflow:visible}.chart-legend,.donut-legend{display:flex;gap:14px;flex-wrap:wrap;margin-top:12px;font-size:12px;color:#64748b}.chart-legend span{display:flex;align-items:center;gap:6px}.chart-legend i,.donut-legend i{display:inline-block;width:9px;height:9px;border-radius:50%}.donut-layout{display:flex;align-items:center;gap:22px;flex-wrap:wrap}.donut{width:150px;height:150px;border-radius:50%;display:grid;place-items:center;flex:none}.donut>div{width:92px;height:92px;border-radius:50%;background:white;display:flex;flex-direction:column;align-items:center;justify-content:center}.donut b{font-size:21px}.donut small{font-size:11px;color:#64748b}.donut-legend{display:grid;gap:9px;min-width:140px}.donut-legend div{display:grid;grid-template-columns:10px 1fr auto;gap:8px;align-items:center}.session-bars{display:grid;gap:16px}.status-row{display:grid;grid-template-columns:140px 1fr 70px;gap:12px;align-items:center}.session-row{display:grid;grid-template-columns:220px 1fr 100px 120px;gap:12px;align-items:center}.session-row span,.session-row small{display:block;color:#64748b;font-size:12px}.bar-track{height:12px;background:#edf2f7;border-radius:20px;overflow:hidden}.bar-track i{display:block;height:100%;background:linear-gradient(90deg,#2563eb,#0d9488);border-radius:20px}.page-size{display:flex;align-items:center;gap:6px;color:#64748b;font-size:13px}.page-size select{border:1px solid #d9e1ea;border-radius:9px;padding:8px}.event-page-summary{font-size:13px;color:#64748b;margin:8px 0}.event-pagination{display:flex;justify-content:flex-end;align-items:center;gap:8px;margin-top:14px;flex-wrap:wrap}.event-pagination button{border:1px solid #d9e1ea;border-radius:8px;padding:7px 11px;background:#fff;color:#123c8c;cursor:pointer}.event-pagination button:disabled{opacity:.45;cursor:not-allowed}.event-pagination span{font-size:13px;color:#64748b}@media(max-width:900px){.session-row{grid-template-columns:1fr 1fr}.analytics-head{display:block}.analytics-actions{margin-top:16px}.cards{grid-template-columns:repeat(2,1fr)}.grid{grid-template-columns:1fr}}`;
