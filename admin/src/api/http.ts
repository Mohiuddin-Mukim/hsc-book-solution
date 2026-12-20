import { authStore } from "../auth/authStore";
import type { LoginResponse, AuthUser } from "../auth/types";
const API = import.meta.env.VITE_API_BASE_URL ?? "/api/v1";
let refreshPromise: Promise<LoginResponse | null> | null = null;
function refreshSession(){
  if(!refreshPromise) refreshPromise=(async()=>{
    const rr=await fetch(`${API}/auth/refresh`,{method:"POST",headers:{"Content-Type":"application/json","X-Client-Type":"ADMIN_WEB"},credentials:"include"});
    if(!rr.ok) return null; const x:LoginResponse=await rr.json(); authStore.setLogin(x); return x;
  })().finally(()=>{refreshPromise=null;});
  return refreshPromise;
}
export async function apiFetch(path: string, init: RequestInit = {}, auth = true) {
  const h = new Headers(init.headers);
  h.set("Content-Type", "application/json");
  if (auth && authStore.getToken())
    h.set("Authorization", `Bearer ${authStore.getToken()}`);
  h.set("X-Client-Type", "ADMIN_WEB");
  const r = await fetch(`${API}${path}`, {
    ...init,
    headers: h,
    credentials: "include",
  });
  if (r.status === 401 && auth) {
    const x = await refreshSession();
    if (x) return apiFetch(path, init, false);
    authStore.clear(); location.href = "/login";
  }
  if (!r.ok) {
    const e = await r.json().catch(() => ({ message: "Request failed" }));
    const message = e.message ?? e.detail ?? "Request failed";
    if (typeof window !== "undefined") window.dispatchEvent(new CustomEvent("hsc-api-error", {detail:{status:r.status,message,correlationId:e.correlationId??e.correlation_id,path,details:e.details}}));
    throw new Error(message);
  }
  return r;
}
export async function googleLogin(idToken:string){
  const r=await apiFetch("/auth/google",{method:"POST",body:JSON.stringify({idToken})},false);
  const x:LoginResponse=await r.json(); authStore.setLogin(x); return x;
}

export async function login(email: string, password: string) {
  const r = await apiFetch(
    "/auth/login",
    { method: "POST", body: JSON.stringify({ email, password }) },
    false,
  );
  const x: LoginResponse = await r.json();
  authStore.setLogin(x);
  return x;
}
export async function logout() {
  await apiFetch("/auth/logout", { method: "POST", body: "{}" }, true).catch(
    () => {},
  );
  authStore.clear();
}
export async function me() {
  const r = await apiFetch("/auth/me");
  return r.json() as Promise<AuthUser>;
}

export async function rawJson<T=unknown>(path:string, init:RequestInit={}){ const r=await apiFetch(path,init,true); return r.json() as Promise<T>; }
