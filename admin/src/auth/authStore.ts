import type { AuthUser, LoginResponse } from "./types";

let accessToken: string | null = null;
let user: AuthUser | null = null;
let expiresAt = 0;
const KEY = "hsc_admin_session";

export const authStore = {
  getToken: () => accessToken,
  getUser: () => user,
  setLogin: (r: LoginResponse) => {
    accessToken = r.accessToken;
    expiresAt = Date.parse(r.expiresAt);
    user = {
      userId: r.userId,
      email: r.email,
      displayName: r.email,
      roles: r.roles,
      permissions: r.permissions,
      preferredVersion: r.preferredVersion,
    };
    try {
      sessionStorage.setItem(KEY, JSON.stringify({ accessToken, expiresAt, user }));
    } catch {
      // Ignore storage write errors in restricted browser contexts
    }
  },
  restore: () => {
    try {
      const raw = sessionStorage.getItem(KEY);
      if (!raw) return;
      const x = JSON.parse(raw);
      accessToken = x.accessToken;
      expiresAt = x.expiresAt;
      user = x.user;
    } catch {
      // Ignore malformed or inaccessible session storage data
    }
  },
  clear: () => {
    accessToken = null;
    user = null;
    expiresAt = 0;
    try {
      sessionStorage.removeItem(KEY);
    } catch {
      // Ignore storage remove errors in restricted browser contexts
    }
  },
  isExpired: () => !accessToken || Date.now() >= expiresAt - 30000,
  has: (permission: string) =>
    user?.permissions.includes(permission) ||
    user?.roles.includes("SUPER_ADMIN") ||
    false,
};