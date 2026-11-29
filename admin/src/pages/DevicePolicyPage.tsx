import { useEffect, useState } from "react";
import {
  devicePolicy,
  updateDevicePolicy,
  type DevicePolicy,
} from "../api/devices";

export default function DevicePolicyPage() {
  const [p, setP] = useState<DevicePolicy | null>(null);
  const [msg, setMsg] = useState("");
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    devicePolicy()
      .then(setP)
      .catch((e) =>
        setMsg(e instanceof Error ? e.message : "Failed to load policy"),
      );
  }, []);

  if (!p) return <div style={{ padding: 30 }}>{msg || "Loading…"}</div>;

  const currentPolicy = p;

  async function save() {
    setSaving(true);
    setMsg("");
    try {
      setP(
        await updateDevicePolicy({
          maxActiveDevices: currentPolicy.maxActiveDevices,
          userResetLimit: currentPolicy.userResetLimit,
          resetWindowDays: currentPolicy.resetWindowDays,
        }),
      );
      setMsg("Device policy saved.");
    } catch (e) {
      setMsg(e instanceof Error ? e.message : "Save failed");
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="dpol">
      <style>{styles}</style>
      <span>SUPPORT POLICY</span>
      <h1>Device policy</h1>
      <p>
        Keep these values configurable until the final launch policy is
        approved.
      </p>
      {msg && <div className="msg">{msg}</div>}
      <div className="card">
        <label>
          Maximum active devices
          <input
            type="number"
            min="1"
            max="10"
            value={currentPolicy.maxActiveDevices}
            onChange={(e) =>
              setP({
                ...currentPolicy,
                maxActiveDevices: Number(e.target.value),
              })
            }
          />
        </label>
        <label>
          User reset limit
          <input
            type="number"
            min="0"
            max="20"
            value={currentPolicy.userResetLimit}
            onChange={(e) =>
              setP({ ...currentPolicy, userResetLimit: Number(e.target.value) })
            }
          />
        </label>
        <label>
          Reset window (days)
          <input
            type="number"
            min="1"
            max="365"
            value={currentPolicy.resetWindowDays}
            onChange={(e) =>
              setP({
                ...currentPolicy,
                resetWindowDays: Number(e.target.value),
              })
            }
          />
        </label>
        <button disabled={saving} onClick={save}>
          {saving ? "Saving…" : "Save policy"}
        </button>
      </div>
    </div>
  );
}

const styles = `.dpol{max-width:720px;margin:auto;padding:30px 24px}.dpol>span{font-size:11px;font-weight:800;letter-spacing:.1em;color:#0f8f87}.dpol h1{margin:6px 0}.dpol>p{color:#64748b}.card{background:#fff;border:1px solid #e2e8f0;border-radius:15px;padding:22px}.card label{display:block;font-size:12px;font-weight:800;margin:18px 0}.card input{display:block;width:100%;margin-top:7px;padding:10px;border:1px solid #d8e0ea;border-radius:8px}.card button{border:0;background:#173f8a;color:#fff;border-radius:9px;padding:10px 16px;font-weight:800}.msg{padding:10px;background:#ecfdf5;color:#05624f;border-radius:9px;margin:12px 0}`;