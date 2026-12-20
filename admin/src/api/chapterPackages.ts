import { authStore } from "../auth/authStore";

const API = import.meta.env.VITE_API_BASE_URL ?? "http://localhost:8080/api/v1";

async function request(path: string, init: RequestInit = {}) {
  const headers = new Headers(init.headers);
  if (!(init.body instanceof FormData)) headers.set("Content-Type", "application/json");
  headers.set("X-Client-Type", "ADMIN_WEB");
  const token = authStore.getToken();
  if (token) headers.set("Authorization", `Bearer ${token}`);
  const response = await fetch(`${API}${path}`, { ...init, headers, credentials: "include" });
  if (!response.ok) {
    const body = await response.json().catch(() => ({ message: "Request failed" }));
    throw new Error(body.message ?? `Request failed (${response.status})`);
  }
  return response;
}

export type PackageMode = "CREATE_ONLY" | "UPDATE_AS_NEW_VERSION" | "SKIP_DUPLICATES";

export const chapterPackageApi = {
  validate: (chapterId: string, packageJson: unknown) =>
    request(`/admin/chapters/${encodeURIComponent(chapterId)}/packages/validate`, {
      method: "POST", body: JSON.stringify(packageJson),
    }).then(r => r.json() as Promise<Record<string, unknown>>),

  import: (chapterId: string, packageJson: unknown, mode: PackageMode, submitForReview: boolean, idempotencyKey: string) =>
    request(`/admin/chapters/${encodeURIComponent(chapterId)}/packages/import`, {
      method: "POST",
      body: JSON.stringify({ packageJson, mode, submitForReview, idempotencyKey }),
    }).then(r => r.json() as Promise<Record<string, unknown>>),

  validateZip: (chapterId: string, file: File) => {
    const form = new FormData(); form.append("file", file);
    return request(`/admin/chapters/${encodeURIComponent(chapterId)}/packages/zip/validate`, {
      method: "POST", body: form,
    }).then(r => r.json() as Promise<Record<string, unknown>>);
  },

  importZip: (chapterId: string, file: File, mode: PackageMode, submitForReview: boolean, idempotencyKey: string) => {
    const form = new FormData();
    form.append("file", file); form.append("mode", mode);
    form.append("submitForReview", String(submitForReview)); form.append("idempotencyKey", idempotencyKey);
    return request(`/admin/chapters/${encodeURIComponent(chapterId)}/packages/zip`, {
      method: "POST", body: form,
    }).then(r => r.json() as Promise<Record<string, unknown>>);
  },
};
