"use client";
import Link from "next/link";
import { useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { api, getErrorMessage, setToken } from "@/lib/api";
import { useAppStore } from "@/store/app-store";
import { Alert } from "./alert";
import { Brand } from "./brand";
import { GoogleSignIn } from "./google-signin";
import type {
  AuthLoginResponse,
  RegisterResponse,
  PasswordOtpResponse,
  PasswordOtpVerified,
} from "@/lib/contracts";
export function AuthForm({
  mode,
}: {
  mode: "login" | "register" | "forgot" | "reset";
}) {
  const bn = useAppStore((s) => s.language === "bn");
  const setUser = useAppStore((s) => s.setUser);
  const setAuthReady = useAppStore((s) => s.setAuthReady);
  const router = useRouter();
  const params = useSearchParams();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [info, setInfo] = useState("");
  useEffect(() => {
    if (params.get("registered") === "1")
      setInfo(
        bn
          ? "অ্যাকাউন্ট তৈরি হয়েছে। এখন লগইন করুন।"
          : "Account created. Please sign in.",
      );
  }, [params, bn]);
  const [challenge, setChallenge] = useState("");
  const [verified, setVerified] = useState("");
  const [form, setForm] = useState({
    name: "",
    email: "",
    password: "",
    otp: "",
    newPassword: "",
  });
  const text = {
    login: bn ? "আপনার অ্যাকাউন্টে প্রবেশ করুন" : "Welcome back",
    register: bn
      ? "শেখা শুরু করতে অ্যাকাউন্ট খুলুন"
      : "Create your student account",
    forgot: bn ? "পাসওয়ার্ড রিসেট করুন" : "Reset your password",
    reset: bn ? "নতুন পাসওয়ার্ড সেট করুন" : "Set a new password",
  };
  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError("");
    setInfo("");
    try {
      if (mode === "login") {
        const d = await api<AuthLoginResponse>(
          "/auth/login",
          {
            method: "POST",
            body: JSON.stringify({
              email: form.email,
              password: form.password,
            }),
          },
          false,
        );
        setToken(d.accessToken);
        setUser({
          userId: d.userId,
          email: d.email,
          roles: d.roles || [],
          permissions: d.permissions || [],
          preferredVersion: d.preferredVersion,
        });
        setAuthReady(true);
        const requested = params.get("next") || "/dashboard";
        router.replace(
          requested.startsWith("/") && !requested.startsWith("//")
            ? requested
            : "/dashboard",
        );
      } else if (mode === "register") {
        await api<RegisterResponse>(
          "/auth/register",
          {
            method: "POST",
            body: JSON.stringify({
              email: form.email,
              password: form.password,
              displayName: form.name,
              preferredVersion: bn ? "BANGLA_VERSION" : "ENGLISH_VERSION",
            }),
          },
          false,
        );
        router.push("/login?registered=1");
      } else if (mode === "forgot" && !challenge) {
        const d = await api<PasswordOtpResponse>(
          "/auth/password-reset/request-otp",
          { method: "POST", body: JSON.stringify({ email: form.email }) },
          false,
        );
        setChallenge(d.challengeId);
        setInfo(
          bn
            ? "ইমেইলে OTP পাঠানো হয়েছে।"
            : "An OTP has been sent to your email.",
        );
      } else if (mode === "forgot" && challenge && !verified) {
        const d = await api<PasswordOtpVerified>(
          "/auth/password-reset/verify-otp",
          {
            method: "POST",
            body: JSON.stringify({ challengeId: challenge, otp: form.otp }),
          },
          false,
        );
        setVerified(d.resetToken || "");
        setInfo(bn ? "OTP যাচাই হয়েছে।" : "OTP verified.");
      } else if (mode === "forgot" && verified) {
        await api(
          "/auth/password-reset/reset",
          {
            method: "POST",
            body: JSON.stringify({
              resetToken: verified,
              newPassword: form.newPassword,
            }),
          },
          false,
        );
        setInfo(
          bn
            ? "পাসওয়ার্ড পরিবর্তন হয়েছে। লগইন করুন।"
            : "Password updated. Please sign in.",
        );
        router.push("/login");
      } else if (mode === "reset") {
        const resetToken = params.get("resetToken");
        if (!resetToken)
          throw new Error(
            bn
              ? "রিসেট লিংকটি সঠিক নয় বা মেয়াদ শেষ হয়েছে।"
              : "This password reset link is invalid or expired.",
          );
        await api(
          "/auth/password-reset/reset",
          {
            method: "POST",
            body: JSON.stringify({ resetToken, newPassword: form.newPassword }),
          },
          false,
        );
        router.push("/login");
      }
    } catch (e: unknown) {
      setError(
        getErrorMessage(e, bn ? "অনুরোধটি সম্পন্ন করা যায়নি।" : "Request failed"),
      );
    } finally {
      setBusy(false);
    }
  }
  return (
    <div className="auth-wrap">
      <div className="auth-card">
        <Brand />
        <div className="auth-heading">
          <h1>{text[mode]}</h1>
          <p>
            {mode === "login"
              ? bn
                ? "আপনার পড়াশোনার জায়গায় ফিরে আসুন।"
                : "Continue your learning journey."
              : mode === "register"
                ? bn
                  ? "আপনার অগ্রগতি ও বুকমার্ক এক জায়গায় রাখুন।"
                  : "Keep your learning progress and bookmarks in one place."
                : bn
                  ? "নিরাপদে অ্যাকাউন্টে ফিরে আসুন।"
                  : "Get back into your account securely."}
          </p>
        </div>
        {error && <Alert message={error} />}
        {info && <div className="success-alert">{info}</div>}
        <form onSubmit={submit} className="form-stack">
          {mode === "register" && (
            <label>
              {bn ? "নাম" : "Display name"}
              <input
                required
                minLength={2}
                value={form.name}
                onChange={(e) => setForm({ ...form, name: e.target.value })}
                placeholder={bn ? "আপনার নাম" : "Your name"}
              />
            </label>
          )}
          {(mode === "login" || mode === "register" || mode === "forgot") && (
            <label>
              {bn ? "ইমেইল" : "Email"}
              <input
                type="email"
                required
                value={form.email}
                onChange={(e) => setForm({ ...form, email: e.target.value })}
                placeholder="you@example.com"
                autoComplete="email"
              />
            </label>
          )}
          {(mode === "login" || mode === "register") && (
            <label>
              {bn ? "পাসওয়ার্ড" : "Password"}
              <input
                type="password"
                required
                minLength={8}
                value={form.password}
                onChange={(e) => setForm({ ...form, password: e.target.value })}
                autoComplete={
                  mode === "login" ? "current-password" : "new-password"
                }
              />
            </label>
          )}
          {mode === "forgot" && challenge && !verified && (
            <label>
              OTP
              <input
                required
                inputMode="numeric"
                value={form.otp}
                onChange={(e) => setForm({ ...form, otp: e.target.value })}
              />
            </label>
          )}
          {(mode === "reset" || (mode === "forgot" && verified)) && (
            <label>
              {bn ? "নতুন পাসওয়ার্ড" : "New password"}
              <input
                type="password"
                required
                minLength={8}
                value={form.newPassword}
                onChange={(e) =>
                  setForm({ ...form, newPassword: e.target.value })
                }
              />
            </label>
          )}
          <button className="btn btn-primary btn-block btn-lg" disabled={busy}>
            {busy
              ? bn
                ? "অপেক্ষা করুন…"
                : "Please wait…"
              : mode === "login"
                ? bn
                  ? "লগইন"
                  : "Sign in"
                : mode === "register"
                  ? bn
                    ? "অ্যাকাউন্ট তৈরি করুন"
                    : "Create account"
                  : mode === "forgot"
                    ? verified
                      ? bn
                        ? "পাসওয়ার্ড পরিবর্তন"
                        : "Reset password"
                      : challenge
                        ? bn
                          ? "OTP যাচাই"
                          : "Verify OTP"
                        : bn
                          ? "OTP পাঠান"
                          : "Send OTP"
                    : bn
                      ? "পাসওয়ার্ড পরিবর্তন"
                      : "Reset password"}
          </button>
        </form>
        {mode === "login" && (
          <>
            <div className="auth-divider">
              <span>{bn ? "অথবা" : "or"}</span>
            </div>
            <GoogleSignIn />
          </>
        )}
        {mode === "login" && (
          <div className="auth-links">
            <Link href="/forgot-password">
              {bn ? "পাসওয়ার্ড ভুলে গেছেন?" : "Forgot password?"}
            </Link>
            <span>
              {bn ? "নতুন এখানে?" : "New here?"}{" "}
              <Link href="/register">
                {bn ? "অ্যাকাউন্ট খুলুন" : "Create an account"}
              </Link>
            </span>
          </div>
        )}
        {mode === "register" && (
          <p className="auth-bottom">
            {bn ? "ইতোমধ্যে অ্যাকাউন্ট আছে?" : "Already have an account?"}{" "}
            <Link href="/login">{bn ? "লগইন করুন" : "Sign in"}</Link>
          </p>
        )}
        {mode === "forgot" && (
          <p className="auth-bottom">
            <Link href="/login">
              {bn ? "লগইনে ফিরে যান" : "Back to sign in"}
            </Link>
          </p>
        )}
        <p className="auth-terms">
          {bn ? "চালিয়ে গেলে আপনি আমাদের" : "By continuing, you agree to our"}{" "}
          <Link href="/terms">{bn ? "শর্তাবলি" : "Terms"}</Link>{" "}
          {bn ? "ও" : "and"}{" "}
          <Link href="/privacy">{bn ? "গোপনীয়তা নীতি" : "Privacy Policy"}</Link>
          -তে সম্মত হচ্ছেন।
        </p>
      </div>
    </div>
  );
}
