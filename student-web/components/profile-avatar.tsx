"use client";
import { useEffect, useRef, useState } from "react";
import { Camera, UserRound } from "lucide-react";
import { getToken, getErrorMessage, api } from "@/lib/api";
export function ProfileAvatar({
  hasAvatar,
  onUploaded,
  editable = true,
  size,
  version,
}: {
  hasAvatar: boolean;
  onUploaded: () => void;
  editable?: boolean;
  size?: number;
  version?: string;
}) {
  const [src, setSrc] = useState("");
  const [reload, setReload] = useState(0);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const input = useRef<HTMLInputElement>(null);
  useEffect(() => {
    if (!hasAvatar) {
      setSrc("");
      return;
    }
    let object = "";
    let active = true;
    const base = (
      process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
    ).replace(/\/$/, "");
    fetch(`${base}/api/v1/student/profile/avatar`, {
      headers: getToken() ? { Authorization: `Bearer ${getToken()}` } : {},
      credentials: "include",
    })
      .then((r) => {
        if (!r.ok) throw new Error();
        return r.blob();
      })
      .then((b) => {
        object = URL.createObjectURL(b);
        if (active) setSrc(object);
      })
      .catch(() => {});
    return () => {
      active = false;
      if (object) URL.revokeObjectURL(object);
    };
  }, [hasAvatar, version, reload]);
  async function upload(file?: File) {
    if (!file) return;
    setError("");
    setBusy(true);
    try {
      const data = new FormData();
      data.append("file", file);
      await api("/student/profile/avatar", { method: "POST", body: data });
      setReload((v) => v + 1);
      onUploaded();
    } catch (e: unknown) {
      setError(getErrorMessage(e, "Upload failed"));
    } finally {
      setBusy(false);
    }
  }
  const style = size
    ? { width: size, height: size, flexBasis: size }
    : undefined;
  return (
    <div className={`avatar-upload${editable ? "" : " avatar-readonly"}`}>
      <button
        type="button"
        className="profile-avatar"
        style={style}
        onClick={() => editable && input.current?.click()}
        aria-label={editable ? "Upload profile picture" : "Profile picture"}
      >
        {src ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={src} alt="Profile avatar" />
        ) : (
          <UserRound size={size ? Math.max(16, size * 0.43) : 30} />
        )}
        {editable && (
          <span>
            <Camera size={13} />
          </span>
        )}
      </button>
      {editable && (
        <input
          ref={input}
          hidden
          type="file"
          accept="image/png,image/jpeg,image/webp"
          onChange={(e) => upload(e.target.files?.[0])}
        />
      )}
      {editable && busy && <small>Uploading…</small>}
      {error && <small className="error-text">{error}</small>}
    </div>
  );
}