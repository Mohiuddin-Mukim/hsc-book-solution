import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { analyticsDashboard, type AnalyticsDashboard, type AnalyticsMetric } from "../api/analytics";

export default function AnalyticsOverview() {
  const [data, setData] = useState<AnalyticsDashboard | null>(null);
  useEffect(() => {
    const to = new Date().toISOString().slice(0, 10);
    const fromDate = new Date(); fromDate.setDate(fromDate.getDate() - 6);
    analyticsDashboard(fromDate.toISOString().slice(0, 10), to).then(setData).catch(() => setData(null));
  }, []);
  const rows: AnalyticsMetric[] = data?.trafficTrend ?? [];
  const dates: string[] = [...new Set(rows.map((row: AnalyticsMetric) => row.date))].sort();
  const values: number[] = dates.map(date => rows.filter((row: AnalyticsMetric) => row.date === date).reduce((sum: number, row: AnalyticsMetric) => sum + Number(row.count || 0), 0));
  const max = Math.max(1, ...values);
  const platforms: AnalyticsMetric[] = data?.platformBreakdown ?? [];
  return <section className="stat-card admin-analytics-overview">
    <div className="analytics-overview-head"><div><span className="icon">↗</span><strong>Platform activity</strong><p>Website and mobile app traffic over the last 7 days.</p></div><Link to="/analytics">Open analytics →</Link></div>
    {!data ? <p className="analytics-overview-empty">Analytics summary is unavailable right now.</p> : <>
      <div className="analytics-overview-chart" role="img" aria-label="Daily Web and mobile screen views">
        {values.length ? values.map((value, index) => <div className="analytics-overview-bar" key={dates[index]} title={`${dates[index]}: ${value} views`}><i style={{ height: `${Math.max(4, value / max * 100)}%` }} /><small>{dates[index].slice(5)}</small></div>) : <p>No screen views recorded yet.</p>}
      </div>
      <div className="analytics-overview-platforms">{platforms.map(row => <span key={row.dimensionValue}><b>{row.dimensionValue}</b>{Number(row.sum || 0).toLocaleString()} visitors</span>)}</div>
    </>}
    <style>{`.admin-analytics-overview{grid-column:1/-1}.analytics-overview-head{display:flex;justify-content:space-between;gap:16px;align-items:flex-start}.analytics-overview-head p{margin:6px 0;color:#64748b}.analytics-overview-head a{white-space:nowrap;font-weight:700}.analytics-overview-chart{height:130px;display:flex;align-items:flex-end;gap:12px;padding:12px 4px 0;border-bottom:1px solid #e2e8f0}.analytics-overview-chart>p{color:#64748b}.analytics-overview-bar{height:100%;flex:1;display:flex;flex-direction:column;justify-content:flex-end;align-items:center;gap:6px;min-width:0}.analytics-overview-bar i{display:block;width:min(34px,70%);background:linear-gradient(180deg,#0d9488,#2563eb);border-radius:7px 7px 0 0;min-height:3px}.analytics-overview-bar small{font-size:10px;color:#64748b}.analytics-overview-platforms{display:flex;gap:18px;flex-wrap:wrap;margin-top:12px;color:#64748b;font-size:12px}.analytics-overview-platforms span{display:flex;gap:6px}.analytics-overview-platforms b{color:#0f172a}.analytics-overview-empty{color:#64748b}`}</style>
  </section>;
}
