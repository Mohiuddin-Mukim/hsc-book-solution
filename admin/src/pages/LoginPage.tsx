import { useEffect, useRef, useState, type FormEvent } from "react";
import { useNavigate } from "react-router-dom";
import { googleLogin, login } from "../api/http";

interface GoogleCredentialResponse {
  credential?: string;
}

interface GoogleAccountsId {
  initialize: (config: {
    client_id: string | undefined;
    callback: (response: GoogleCredentialResponse) => void | Promise<void>;
  }) => void;
  renderButton: (
    parent: HTMLElement,
    options: {
      theme: string;
      size: string;
      width: number;
      text: string;
    }
  ) => void;
}

interface GoogleWindow extends Window {
  google?: {
    accounts?: {
      id?: GoogleAccountsId;
    };
  };
}

export default function LoginPage() {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const nav = useNavigate();
  const googleRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const googleId = (window as GoogleWindow).google?.accounts?.id;
    if (!googleId || !googleRef.current) return;

    googleId.initialize({
      client_id: import.meta.env.VITE_GOOGLE_WEB_CLIENT_ID,
      callback: async (response) => {
        if (!response.credential) {
          setError("Google sign-in failed");
          return;
        }
        try {
          await googleLogin(response.credential);
          nav("/");
        } catch (e) {
          setError(e instanceof Error ? e.message : "Google sign-in failed");
        }
      },
    });

    googleId.renderButton(googleRef.current, {
      theme: "outline",
      size: "large",
      width: 320,
      text: "continue_with",
    });
  }, [nav]);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError("");
    const normalized = email.trim().toLowerCase();
    if (!/^[^\s@]+@[^\s@]+\.[A-Za-z]{2,63}$/.test(normalized)) {
      setError("Enter a valid email address.");
      setBusy(false);
      return;
    }
    try {
      await login(normalized, password);
      nav("/");
    } catch (x) {
      setError(x instanceof Error ? x.message : "Login failed");
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="auth">
      <form onSubmit={submit}>
        <h1>HSC Academic Solution</h1>
        <p>Admin Login</p>
        <label>
          Email
          <input
            type="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
        </label>
        <label>
          Password
          <input
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
            minLength={8}
          />
        </label>
        {error && (
          <div role="alert" className="error">
            {error}
          </div>
        )}
        <button disabled={busy}>{busy ? "Signing in…" : "Sign in"}</button>
        <div
          ref={googleRef}
          style={{ marginTop: 12, display: "flex", justifyContent: "center" }}
        />
      </form>
    </main>
  );
}