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
  platformBreakdown: AnalyticsMetric[];
  trafficTrend: AnalyticsMetric[];
  sessionMetrics: Array<{platform:string;sessions:number;uniqueUsers:number;totalDurationMs:number;averageDurationMs:number;totalActiveDurationMs:number}>;
  crossPlatformUsers: number;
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

export interface FinancialReport { from:string; to:string; totals:Record<string,number>; byPlan:Array<Record<string,unknown>>; byMethod:Array<Record<string,unknown>>; byDay:Array<Record<string,unknown>>; }
export async function financialReport(from?:string,to?:string){const q=new URLSearchParams();if(from)q.set("from",from);if(to)q.set("to",to);return rawJson<FinancialReport>(`/analytics/admin/financial${q.toString()?`?${q}`:""}`);}

export interface AnalyticsEvent {
  id:string; userId:string; eventName:string; eventTime:string;
  capturedOffline:boolean; syncReceivedAt:string; clientPlatform:string; appVersion?:string;
  featureKey?:string; screenName?:string; chapterId?:string; blockId?:string; questionId?:string; sessionId?:string; sessionDurationMs?:number; activeDurationMs?:number;
  properties:Record<string,unknown>;
}
export interface AnalyticsEventPage {
  items: AnalyticsEvent[];
  count: number;
  page: number;
  pageSize: number;
  totalPages: number;
}
export async function analyticsEvents(filters:{from?:string;to?:string;userId?:string;eventName?:string;feature?:string;platform?:string;offlineOnly?:boolean;page?:number;pageSize?:number}) {
  const q=new URLSearchParams();
  Object.entries(filters).forEach(([k,v])=>{if(v!==undefined&&v!==null&&v!=="")q.set(k,String(v));});
  return rawJson<AnalyticsEventPage>(`/analytics/admin/events?${q.toString()}`);
}
