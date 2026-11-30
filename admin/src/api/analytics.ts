import { rawJson } from "./http";

export interface AnalyticsMetric {
  date: string;
  eventName: string;
  dimensionKey: string;
  dimensionValue: string;
  count: number;
  sum: number;
}
export interface AnalyticsDashboard {
  from: string;
  to: string;
  totals: AnalyticsMetric[];
  contentUsage: AnalyticsMetric[];
  searchGaps: AnalyticsMetric[];
  downloads: AnalyticsMetric[];
  imports: AnalyticsMetric[];
  subscriptionFunnel: AnalyticsMetric[];
  paymentOutcomes: AnalyticsMetric[];
}
export async function analyticsDashboard(from?: string, to?: string) {
  const q = new URLSearchParams();
  if (from) q.set("from", from);
  if (to) q.set("to", to);
  return rawJson<AnalyticsDashboard>(
    `/analytics/admin/dashboard${q.toString() ? `?${q}` : ""}`,
  );
}
export async function refreshAnalytics() {
  return rawJson<number>("/analytics/admin/aggregate", {
    method: "POST",
    body: "{}",
  });
}
