import type { Page } from "./types";
const BASE = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/$/, "");
export class ApiError extends Error {
  constructor(
    public status: number,
    message: string,
    public code?: string,
  ) {
    super(message);
    this.name = "ApiError";
  }
}
export function getToken() {
  if (typeof window === "undefined") return null;
  return localStorage.getItem("hsc_access_token");
}
export function setToken(t: string | null) {
  if (typeof window === "undefined") return;
  if (t) {
    localStorage.setItem("hsc_access_token", t);
  } else {
    localStorage.removeItem("hsc_access_token");
  }
}
let refreshing: Promise<boolean> | null = null;
async function refresh() {
  if (refreshing) return refreshing;
  refreshing = (async () => {
    try {
      const r = await fetch(`${BASE}/api/v1/auth/refresh`, {
        method: "POST",
        credentials: "include",
        headers: { "X-Client-Type": "WEB", "Content-Type": "application/json" },
      });
      if (!r.ok) return false;
      const d = await r.json();
      if (d.accessToken) setToken(d.accessToken);
      return !!d.accessToken;
    } catch {
      return false;
    } finally {
      refreshing = null;
    }
  })();
  return refreshing;
}
export async function api<T>(
  path: string,
  init: RequestInit = {},
  retry = true,
): Promise<T> {
  const token = getToken();
  const headers = new Headers(init.headers);
  if (!(init.body instanceof FormData) && !headers.has("Content-Type"))
    headers.set("Content-Type", "application/json");
  headers.set("X-Client-Type", "WEB");
  if (token) headers.set("Authorization", `Bearer ${token}`);
  let res: Response;
  try {
    res = await fetch(`${BASE}/api/v1${path}`, {
      ...init,
      headers,
      credentials: "include",
      cache: "no-store",
    });
  } catch {
    const bn =
      typeof window === "undefined" ||
      localStorage.getItem("hsc_language") !== "en";
    throw new ApiError(
      0,
      bn
        ? "সার্ভারের সাথে সংযোগ করা যাচ্ছে না। ইন্টারনেট ও সার্ভারের ঠিকানা পরীক্ষা করুন।"
        : "Unable to connect to the server. Check your internet connection and API URL.",
      "NETWORK_ERROR",
    );
  }
  const skipRefresh = [
    "/auth/login",
    "/auth/register",
    "/auth/refresh",
    "/auth/google",
    "/auth/logout",
    "/auth/password-reset/",
  ];
  if (
    res.status === 401 &&
    !skipRefresh.some((prefix) => path.startsWith(prefix))
  ) {
    if (retry && (await refresh())) return api<T>(path, init, false);
    setToken(null);
    if (typeof window !== "undefined")
      window.dispatchEvent(new Event("hsc:unauthorized"));
  }
  if (res.status === 204) return undefined as T;
  const type = res.headers.get("content-type") || "";
  const body: unknown = type.includes("application/json")
    ? await res.json().catch(() => null)
    : await res.text().catch(() => null);
  if (!res.ok) {
    const bn =
      typeof window === "undefined" ||
      localStorage.getItem("hsc_language") !== "en";
    const bodyObj =
      typeof body === "object" && body !== null
        ? (body as Record<string, unknown>)
        : null;
    const message =
      bodyObj?.message ||
      bodyObj?.detail ||
      bodyObj?.error ||
      bodyObj?.title ||
      (res.status === 401
        ? bn
          ? "আপনার সেশন শেষ হয়েছে। আবার লগইন করুন।"
          : "Your session has expired. Please sign in again."
        : res.status === 403
          ? bn
            ? "এই কাজটি করার অনুমতি নেই।"
            : "You do not have permission to do this."
          : res.status === 404
            ? bn
              ? "অনুরোধ করা তথ্য পাওয়া যায়নি।"
              : "The requested information was not found."
            : res.status === 409
              ? bn
                ? "এই অনুরোধটি বর্তমান অবস্থার সাথে মেলে না।"
                : "This action conflicts with the current state."
              : res.status >= 500
                ? bn
                  ? "সার্ভারে সাময়িক সমস্যা হয়েছে। পরে আবার চেষ্টা করুন।"
                  : "The server is temporarily unavailable. Please try again later."
                : bn
                  ? "অনুরোধটি সম্পন্ন করা যায়নি।"
                  : "The request could not be completed.");
    const code =
      typeof bodyObj?.code === "string" ? bodyObj.code : undefined;
    throw new ApiError(res.status, String(message), code);
  }
  return body as T;
}
export function pageItems<T>(p: Page<T> | T[] | null | undefined): T[] {
  return Array.isArray(p) ? p : p?.items || p?.content || [];
}
export const qs = (o: Record<string, string | number | undefined | null>) => {
  const p = new URLSearchParams();
  Object.entries(o).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== "") p.set(k, String(v));
  });
  return p.toString();
};
export const mediaUrl = (id?: string) =>
  id ? `${BASE}/api/v1/media/${id}` : "";

/** Restore a browser session after a reload/restart using the HttpOnly refresh cookie. */
export async function restoreSession<T = unknown>(): Promise<T> {
  if (!getToken()) {
    const ok = await refresh();
    if (!ok) throw new ApiError(401, "No active session", "SESSION_EXPIRED");
  }
  return api<T>("/auth/me", {}, true);
}

export function getErrorMessage(
  error: unknown,
  fallback = "Request failed",
): string {
  if (error instanceof Error && error.message) return error.message;
  if (typeof error === "object" && error !== null && "message" in error) {
    const msg = (error as { message?: unknown }).message;
    if (typeof msg === "string" && msg) return msg;
  }
  return fallback;
}