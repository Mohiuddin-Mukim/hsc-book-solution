import { useEffect, useState } from "react";
import { adminDevices, resetDevice, type Device } from "../api/devices";

export default function DevicesSupportPage() {
  const [rows, setRows] = useState<Device[]>([]),
    [q, setQ] = useState(""),
    [loading, setLoading] = useState(true);
  const [selected, setSelected] = useState<Device | null>(null),
    [reason, setReason] = useState(""),
    [error, setError] = useState("");
  const load = () => {
    setLoading(true);
    adminDevices(q)
      .then(setRows)
      .catch((e) =>
        setError(e instanceof Error ? e.message : "Failed to load devices"),
      )
      .finally(() => setLoading(false));
  };
  useEffect(load, []);
  async function submit() {
    if (!selected || reason.trim().length < 5) return;
    try {
      await resetDevice(selected.deviceId, reason);
      setSelected(null);
      setReason("");
      load();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Reset failed");
    }
  }
  return (
    <div className="ds">
      <style>{styles}</style>
      <div className="head">
        <div>
          <span>SUPPORT</span>
          <h1>Devices &amp; sessions</h1>
          <p>
            Only operational details needed to help users recover access are
            shown.
          </p>
        </div>
        <div className="search">
          <input
            value={q}
            placeholder="Search email or name"
            onChange={(e) => setQ(e.target.value)}
          />
          <button onClick={load}>Search</button>
        </div>
      </div>
      {error && <div className="err">{error}</div>}
      <div className="card">
        {loading ? (
          <p>Loading…</p>
        ) : (
          <div className="table">
            <table>
              <thead>
                <tr>
                  <th>User</th>
                  <th>Device</th>
                  <th>Platform</th>
                  <th>App</th>
                  <th>Status</th>
                  <th>Last seen</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((x) => (
                  <tr key={x.deviceId}>
                    <td>
                      <b>{x.displayName || "—"}</b>
                      <small>{x.email}</small>
                    </td>
                    <td>{x.deviceName || "Android device"}</td>
                    <td>{x.platform}</td>
                    <td>{x.appVersion || "—"}</td>
                    <td>
                      <span className={"badge " + x.status.toLowerCase()}>
                        {x.status}
                      </span>
                    </td>
                    <td>
                      {x.lastSeenAt
                        ? new Date(x.lastSeenAt).toLocaleString()
                        : "—"}
                    </td>
                    <td>
                      {x.status === "ACTIVE" && (
                        <button
                          className="reset"
                          onClick={() => {
                            setSelected(x);
                            setReason(
                              "Lost phone / compromised account — reset requested by support.",
                            );
                          }}
                        >
                          Reset device
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
      {selected && (
        <div className="overlay">
          <div className="modal">
            <h2>Reset device access?</h2>
            <p>
              {selected.displayName || selected.email} · {selected.deviceName}
            </p>
            <label>
              Audit reason
              <textarea
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                maxLength={500}
              />
            </label>
            <div className="actions">
              <button onClick={() => setSelected(null)}>Cancel</button>
              <button
                className="reset"
                disabled={reason.trim().length < 5}
                onClick={submit}
              >
                Revoke sessions &amp; reset
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
const styles = `.ds{max-width:1450px;margin:auto;padding:28px 24px;color:#0f172a}.head{display:flex;justify-content:space-between;gap:18px;align-items:end;margin-bottom:20px}.head span{font-size:11px;font-weight:800;letter-spacing:.1em;color:#0f8f87}.head h1{margin:6px 0}.head p{color:#64748b;margin:0}.search{display:flex;gap:8px}.search input{padding:10px;border:1px solid #d8e0ea;border-radius:9px;min-width:250px}.search button,.reset{border:0;border-radius:9px;padding:10px 14px;font-weight:700;background:#173f8a;color:#fff}.card{background:#fff;border:1px solid #e2e8f0;border-radius:15px;overflow:auto}.table{overflow:auto}table{border-collapse:collapse;width:100%;min-width:1000px}th,td{padding:13px;border-bottom:1px solid #edf1f5;text-align:left;font-size:12px;vertical-align:top}th{font-size:11px;color:#64748b;background:#f8fafc;text-transform:uppercase}small{display:block;color:#718096;margin-top:4px}.badge{padding:4px 8px;border-radius:999px;font-weight:800;font-size:10px}.badge.active{background:#e9fbf3;color:#08764e}.badge.revoked{background:#fff0f0;color:#a12626}.err{background:#fff0f0;color:#991b1b;padding:11px;border-radius:9px;margin-bottom:15px}.overlay{position:fixed;inset:0;background:rgba(15,23,42,.42);display:grid;place-items:center;padding:20px}.modal{background:#fff;width:min(520px,100%);border-radius:16px;padding:22px}.modal label{display:block;font-size:12px;font-weight:700;margin-top:15px}.modal textarea{display:block;width:100%;min-height:100px;margin-top:7px;padding:10px;border:1px solid #d8e0ea;border-radius:9px}.actions{display:flex;justify-content:flex-end;gap:8px;margin-top:15px}.actions button:first-child{border:0;background:#eef2f7;border-radius:8px;padding:9px 12px}`;
