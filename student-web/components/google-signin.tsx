"use client";
import Script from "next/script";
import { useState } from "react";
import { useRouter } from "next/navigation";
import { api, getErrorMessage, setToken } from "@/lib/api";
import type { AuthLoginResponse } from "@/lib/contracts";
import { useAppStore } from "@/store/app-store";

interface GoogleCredentialResponse {
  credential?: string;
}

interface GoogleButtonConfig {
  theme?: "outline" | "filled_blue" | "filled_black";
  size?: "large" | "medium" | "small";
  shape?: "rectangular" | "pill" | "circle" | "square";
  width?: number;
  text?: "signin_with" | "signup_with" | "continue_with" | "signin";
}

interface GoogleAccountsId {
  initialize: (config: {
    client_id: string;
    callback: (response: GoogleCredentialResponse) => void | Promise<void>;
  }) => void;
  renderButton: (
    parent: HTMLElement | null,
    options: GoogleButtonConfig,
  ) => void;
}

function getGoogleAccountsId(): GoogleAccountsId | undefined {
  const win = window as unknown as {
    google?: { accounts?: { id?: GoogleAccountsId } };
  };
  return win.google?.accounts?.id;
}

export function GoogleSignIn() {
  const router = useRouter();
  const setUser = useAppStore((s) => s.setUser);
  const setAuthReady = useAppStore((s) => s.setAuthReady);
  const bn = useAppStore((s) => s.language === "bn");
  const [error, setError] = useState("");
  const clientId = process.env.NEXT_PUBLIC_GOOGLE_CLIENT_ID;
  if (!clientId) return null;

  function ready() {
    const accountsId = getGoogleAccountsId();
    if (!accountsId) return;

    accountsId.initialize({
      client_id: clientId ?? "",
      callback: async (response: GoogleCredentialResponse) => {
        try {
          const d = await api<AuthLoginResponse>(
            "/auth/google",
            {
              method: "POST",
              body: JSON.stringify({ idToken: response.credential }),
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
          router.push("/dashboard");
        } catch (e: unknown) {
          setError(
            getErrorMessage(
              e,
              bn ? "Google লগইন ব্যর্থ হয়েছে।" : "Google sign-in failed.",
            ),
          );
        }
      },
    });

    accountsId.renderButton(document.getElementById("google-signin"), {
      theme: "outline",
      size: "large",
      shape: "pill",
      width: 320,
      text: "continue_with",
    });
  }

  return (
    <div className="google-signin">
      <Script
        src="https://accounts.google.com/gsi/client"
        strategy="afterInteractive"
        onLoad={ready}
      />
      <div id="google-signin" />
      <small>{bn ? "Google দিয়ে লগইন" : "Google sign-in"}</small>
      {error && <p className="error-text">{error}</p>}
    </div>
  );
}