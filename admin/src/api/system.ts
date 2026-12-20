import { rawJson } from "./http";
export type Role = { code: string; name: string; permissions: string[] };
export type Permission = { code: string; name: string };
export type Flag = {
  code: string;
  enabled: boolean;
  description?: string;
  updatedAt: string;
};
export type RateLimit = {
  scope: string;
  requests: number;
  windowSeconds: number;
  enabled: boolean;
};
export type Health = {
  status: string;
  uptime: string;
  activeUsers15m: number;
  requests1m: number;
  errors5m: number;
  avgResponseMs: number;
  dbLatencyMs: number;
  totalRequests: number;
};
export type ErrorLog = {
  id: string;
  correlationId?: string;
  method: string;
  path: string;
  status: number;
  message?: string;
  actorUserId?: string;
  createdAt: string;
};
export type Audit = {
  id: string;
  actorEmail?: string;
  action: string;
  entityType: string;
  entityId?: string;
  correlationId?: string;
  beforeData?: string;
  afterData?: string;
  createdAt: string;
};
export const systemRoles = () => rawJson<Role[]>("/admin/settings/roles");
export const systemPermissions = () =>
  rawJson<Permission[]>("/admin/settings/permissions");
export const setRolePermissions = (role: string, permissions: string[]) =>
  rawJson<Role>(
    `/admin/settings/roles/${encodeURIComponent(role)}/permissions`,
    { method: "PUT", body: JSON.stringify({ permissions }) },
  );
export const flags = () => rawJson<Flag[]>("/admin/settings/flags");
export const setFlag = (code: string, enabled: boolean, description?: string) =>
  rawJson<Flag>(`/admin/settings/flags/${encodeURIComponent(code)}`, {
    method: "PUT",
    body: JSON.stringify({ enabled, description }),
  });
export const rates = () => rawJson<RateLimit[]>("/admin/settings/rate-limits");
export const setRate = (scope: string, x: RateLimit) =>
  rawJson<RateLimit>(
    `/admin/settings/rate-limits/${encodeURIComponent(scope)}`,
    {
      method: "PUT",
      body: JSON.stringify({
        requests: x.requests,
        windowSeconds: x.windowSeconds,
        enabled: x.enabled,
      }),
    },
  );
export const maintenance = () =>
  rawJson<{ enabled: boolean; message: string }>("/admin/settings/maintenance");
export const setMaintenance = (enabled: boolean, message: string) =>
  rawJson<{ enabled: boolean; message: string }>(
    "/admin/settings/maintenance",
    { method: "PUT", body: JSON.stringify({ enabled, message }) },
  );
export const health = () => rawJson<Health>("/admin/settings/health");
export const errors = () =>
  rawJson<ErrorLog[]>("/admin/settings/errors?limit=50");
export const audit = () => rawJson<Audit[]>("/admin/audit?limit=100");

export type AuditDetail = Audit & { actorName?: string; actorRoles?: string[] };
export const auditDetails = (limit=250, action?:string, entityType?:string) => {
  const p=new URLSearchParams({limit:String(limit)});
  if(action)p.set("action",action); if(entityType)p.set("entityType",entityType);
  return rawJson<AuditDetail[]>(`/admin/audit?${p.toString()}`);
};
