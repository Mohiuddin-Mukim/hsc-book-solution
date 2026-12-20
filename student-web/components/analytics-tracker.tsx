"use client";

import { useEffect } from "react";
import { usePathname } from "next/navigation";
import { getToken } from "@/lib/api";
import { useAppStore } from "@/store/app-store";

const API_BASE = (process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080").replace(/\/$/, "");
const SESSION_KEY = "hsc_web_analytics_session";
const ANON_KEY = "hsc_web_analytics_visitor";
const STARTED_KEY = "hsc_web_analytics_started_at";
const ACTIVE_KEY = "hsc_web_analytics_active_ms";
let initialized = false;
let currentSession = "";
let startedAt = 0;
let activeStartedAt = 0;
let activeMs = 0;
let previousPath = "";
let routeStartedAt = 0;
let pageHidden = false;

function id() {
  if (typeof crypto !== "undefined" && "randomUUID" in crypto) return crypto.randomUUID();
  return `${Date.now()}-${Math.random().toString(16).slice(2)}`;
}
function getSession() {
  try {
    let value = sessionStorage.getItem(SESSION_KEY);
    if (!value) { value = id(); sessionStorage.setItem(SESSION_KEY, value); }
    return value;
  } catch { return id(); }
}
function visitorId() {
  try {
    let value = localStorage.getItem(ANON_KEY);
    if (!value) { value = id(); localStorage.setItem(ANON_KEY, value); }
    return value;
  } catch { return "anonymous"; }
}
function send(eventName: string, properties: Record<string, unknown> = {}, keepalive = false) {
  const body = JSON.stringify({ events: [{ id: id(), eventName, eventTime: new Date().toISOString(), properties: {
    clientPlatform: "WEB", sessionId: currentSession, visitorId: visitorId(), captureMode: "ONLINE",
    ...properties,
  } }] });
  const headers: Record<string,string> = { "Content-Type": "application/json", "X-Client-Type": "WEB" };
  const token = getToken();
  if (token) headers.Authorization = `Bearer ${token}`;
  // fetch(keepalive) preserves Authorization on pagehide; sendBeacon cannot set it.
  void fetch(`${API_BASE}/api/v1/analytics/events/batch`, { method: "POST", headers, body, credentials: "include", keepalive }).catch(() => undefined);
}
export function trackWebEvent(eventName: string, properties: Record<string, unknown> = {}) { send(eventName, properties); }

function activate() { if (pageHidden) { pageHidden = false; activeStartedAt = Date.now(); } }
function deactivate() { if (!pageHidden) { activeMs += Math.max(0, Date.now() - activeStartedAt); pageHidden = true; try { sessionStorage.setItem(ACTIVE_KEY, String(activeMs)); } catch {} } }

export function AnalyticsTracker() {
  const pathname = usePathname();
  const authReady = useAppStore(state => state.authReady);
  useEffect(() => {
    if (!authReady) return;
    if (!initialized) {
      initialized = true;
      currentSession = getSession();
      try {
        startedAt = Number(sessionStorage.getItem(STARTED_KEY)) || Date.now();
        sessionStorage.setItem(STARTED_KEY, String(startedAt));
        activeMs = Number(sessionStorage.getItem(ACTIVE_KEY)) || 0;
      } catch { startedAt = Date.now(); activeMs = 0; }
      activeStartedAt = Date.now();
      pageHidden = document.visibilityState !== "visible";
      if (pageHidden) activeStartedAt = 0;
      send("SESSION_START", { screenName: location.pathname, featureKey: "website" });
    }
    const onVisibility = () => document.visibilityState === "visible" ? activate() : deactivate();
    const onClick = (event: MouseEvent) => {
      const target = event.target instanceof Element ? event.target.closest<HTMLElement>("[data-analytics],a,button,[role=button]") : null;
      if (!target) return;
      const href = target instanceof HTMLAnchorElement ? target.pathname : undefined;
      send("WEB_INTERACTION", { featureKey: target.dataset.analytics || (target instanceof HTMLAnchorElement ? "web.navigation" : "web.action"), screenName: location.pathname, interactionType: target.dataset.analyticsAction || target.tagName.toLowerCase(), destination: href?.slice(0,100) });
    };
    const onPageHide = () => {
      deactivate();
      send("SESSION_END", { screenName: location.pathname, featureKey: "website", durationMs: Math.min(86400000, Math.max(0, Date.now() - startedAt)), activeDurationMs: Math.min(86400000, activeMs) }, true);
    };
    document.addEventListener("visibilitychange", onVisibility);
    document.addEventListener("click", onClick, true);
    window.addEventListener("pagehide", onPageHide);
    return () => {
      document.removeEventListener("visibilitychange", onVisibility);
      document.removeEventListener("click", onClick, true);
      window.removeEventListener("pagehide", onPageHide);
    };
  }, [authReady]);

  useEffect(() => {
    if (!authReady || !pathname) return;
    const now = Date.now();
    if (routeStartedAt && previousPath) {
      send("STUDY_TIME", { screenName: previousPath.slice(0,100), featureKey: "website", durationMs: Math.min(3600000, Math.max(0, now-routeStartedAt)) });
    }
    previousPath = pathname;
    routeStartedAt = now;
    send("SCREEN_VIEW", { screenName: pathname.slice(0, 100), featureKey: "website" });
    const chapter = pathname.match(/\/chapters\/([^/]+)/);
    const question = pathname.match(/\/reader\/([^/]+)/);
    if (chapter) send("CHAPTER_VIEW", { screenName: pathname.slice(0,100), featureKey: "content.chapter", chapterId: chapter[1] });
    if (chapter) send("CHAPTER_READ", { screenName: pathname.slice(0,100), featureKey: "content.chapter", chapterId: chapter[1] });
    if (question) { send("QUESTION_VIEW", { screenName: pathname.slice(0,100), featureKey: "content.question", questionId: question[1] }); send("QUESTION_DETAIL_VIEW", { screenName: pathname.slice(0,100), featureKey: "content.question", questionId: question[1] }); }
  }, [pathname, authReady]);
  return null;
}
