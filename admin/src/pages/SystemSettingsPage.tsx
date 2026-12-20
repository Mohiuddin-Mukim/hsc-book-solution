import { useCallback, useEffect, useState } from "react";
import {
  audit,
  errors,
  flags,
  health,
  maintenance,
  rates,
  setFlag,
  setMaintenance,
  setRate,
  systemPermissions,
  systemRoles,
  setRolePermissions,
  type Audit,
  type ErrorLog,
  type Flag,
  type Health,
  type Permission,
  type RateLimit,
  type Role,
} from "../api/system";

const TABS = ["overview", "rbac", "flags", "rate", "audit", "errors"] as const;
type TabKey = (typeof TABS)[number];

export default function SystemSettingsPage() {
  const [tab, setTab] = useState<TabKey>("overview");
  const [msg, setMsg] = useState("");
  const [H, setH] = useState<Health | null>(null);
  const [F, setF] = useState<Flag[]>([]);
  const [R, setR] = useState<Role[]>([]);
  const [P, setP] = useState<Permission[]>([]);
  const [RL, setRL] = useState<RateLimit[]>([]);
  const [E, setE] = useState<ErrorLog[]>([]);
  const [A, setA] = useState<Audit[]>([]);
  const [M, setM] = useState({ enabled: false, message: "" });
  const [busy, setBusy] = useState(false);
  const [logPage, setLogPage] = useState(1);
  const [logSize, setLogSize] = useState(10);

  const load = useCallback(
    async (silent = false) => {
      try {
        const [h, f, r, p, rl, m] = await Promise.all([
          health(),
          flags(),
          systemRoles(),
          systemPermissions(),
          rates(),
          maintenance(),
        ]);
        setH(h);
        setF(f);
        setR(r);
        setP(p);
        setRL(rl);
        setM(m);
        if (tab === "errors") setE(await errors());
        if (tab === "audit") setA(await audit());
      } catch (e) {
        if (!silent) {
          setMsg(e instanceof Error ? e.message : "Could not load settings");
        }
      }
    },
    [tab],
  );

  useEffect(() => {
    load(false);
    const id = setInterval(() => {
      // Only background-poll live overview/logs so form edits aren't disrupted
      if (tab === "overview" || tab === "audit" || tab === "errors") {
        load(true);
      }
    }, 5000);
    return () => clearInterval(id);
  }, [load, tab]);

  const saveFlag = async (f: Flag) => {
    setBusy(true);
    try {
      await setFlag(f.code, !f.enabled, f.description);
      setMsg(`${f.code} updated`);
      await load(true);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="system-page">
      <div className="page-head">
        <div>
          <span className="eyebrow">SYSTEM CONTROL</span>
          <h1>Advanced admin settings</h1>
          <p>
            RBAC, feature flags, live health, audit trail, rate limits and
            emergency maintenance controls.
          </p>
        </div>
      </div>

      {msg && (
        <div className="notice">
          <span>{msg}</span>
          <button type="button" onClick={() => setMsg("")}>
            ×
          </button>
        </div>
      )}

      <div className="tabs">
        {TABS.map((x) => (
          <button
            type="button"
            className={tab === x ? "tab active" : "tab"}
            onClick={() => setTab(x)}
            key={x}
          >
            {x}
          </button>
        ))}
      </div>

      {tab === "overview" && (
        <Overview
          h={H}
          m={M}
          busy={busy}
          onMaintenance={async (nextEnabled, message) => {
            setBusy(true);
            try {
              const x = await setMaintenance(
                nextEnabled,
                message.trim() || "System maintenance is in progress.",
              );
              setM(x);
              setMsg(
                x.enabled
                  ? "Maintenance mode enabled"
                  : "Maintenance mode disabled",
              );
            } finally {
              setBusy(false);
            }
          }}
        />
      )}

      {tab === "rbac" && (
        <Rbac
          roles={R}
          perms={P}
          busy={busy}
          onSave={async (c, p) => {
            setBusy(true);
            try {
              await setRolePermissions(c, p);
              setMsg(`${c} permissions saved`);
              await load(true);
            } finally {
              setBusy(false);
            }
          }}
        />
      )}

      {tab === "flags" && (
        <section className="panel">
          <div className="panel-title">
            <div>
              <h2>Dynamic feature flags</h2>
              <span>
                Changes are persisted server-side and picked up without an app
                rebuild.
              </span>
            </div>
          </div>
          {F.map((f) => (
            <div className="setting-row" key={f.code}>
              <div>
                <strong>{f.code}</strong>
                <p>{f.description}</p>
              </div>
              <button
                type="button"
                disabled={busy}
                className={f.enabled ? "toggle on" : "toggle"}
                onClick={() => saveFlag(f)}
              >
                {f.enabled ? "ON" : "OFF"}
              </button>
            </div>
          ))}
        </section>
      )}

      {tab === "rate" && (
        <RatePanel
          rows={RL}
          busy={busy}
          onSave={async (x) => {
            setBusy(true);
            try {
              await setRate(x.scope, x);
              setMsg(`${x.scope} saved`);
              await load(true);
            } finally {
              setBusy(false);
            }
          }}
        />
      )}

      {tab === "audit" && <AuditPanel rows={A} page={logPage} pageSize={logSize} onPage={setLogPage} onPageSize={setLogSize} />}
      {tab === "errors" && <ErrorPanel rows={E} page={logPage} pageSize={logSize} onPage={setLogPage} onPageSize={setLogSize} />}
    </div>
  );
}

function Overview({
  h,
  m,
  busy,
  onMaintenance,
}: {
  h: Health | null;
  m: { enabled: boolean; message: string };
  busy: boolean;
  onMaintenance: (enabled: boolean, message: string) => Promise<void>;
}) {
  const [message, setMessage] = useState(m.message);

  useEffect(() => {
    setMessage(m.message);
  }, [m.message]);

  return (
    <>
      <section className="cards">
        {[
          ["Status", h?.status ?? "—"],
          ["Active users · 15m", h?.activeUsers15m ?? 0],
          ["Requests · runtime", h?.totalRequests ?? 0],
          ["Avg response", `${h?.avgResponseMs ?? 0} ms`],
          ["DB latency", `${h?.dbLatencyMs ?? 0} ms`],
        ].map((x) => (
          <div className="stat-card" key={String(x[0])}>
            <span className="icon">•</span>
            <strong>{x[0]}</strong>
            <p>{x[1]}</p>
          </div>
        ))}
      </section>
      <section className="panel">
        <div className="panel-title">
          <div>
            <h2>Emergency maintenance</h2>
            <span>
              Non-admin API traffic receives HTTP 503 while enabled. Admin
              endpoints remain available.
            </span>
          </div>
          <button
            type="button"
            disabled={busy}
            className={m.enabled ? "toggle on" : "toggle"}
            onClick={() => onMaintenance(!m.enabled, message)}
          >
            {m.enabled ? "ENABLED" : "DISABLED"}
          </button>
        </div>
        <textarea
          value={message}
          onChange={(e) => setMessage(e.target.value)}
          placeholder="Maintenance message shown to clients..."
          rows={2}
        />
        {m.enabled && (
          <button
            type="button"
            className="ghost"
            disabled={busy}
            onClick={() => onMaintenance(true, message)}
          >
            Update message
          </button>
        )}
      </section>
    </>
  );
}

function Rbac({
  roles,
  perms,
  busy,
  onSave,
}: {
  roles: Role[];
  perms: Permission[];
  busy: boolean;
  onSave: (c: string, p: string[]) => Promise<void>;
}) {
  const [sel, setSel] = useState("");
  useEffect(() => {
    if (!sel && roles.length > 0) {
      setSel(roles[0].code);
    }
  }, [roles, sel]);

  const role = roles.find((x) => x.code === sel);
  const [chosen, setChosen] = useState<string[]>([]);

  useEffect(() => {
    setChosen(role?.permissions ?? []);
  }, [role]);

  const hasWildcard = chosen.includes("*");

  return (
    <section className="panel">
      <div className="filters two">
        <label>
          Role
          <select value={sel} onChange={(e) => setSel(e.target.value)}>
            {roles.map((r) => (
              <option key={r.code} value={r.code}>
                {r.code}
              </option>
            ))}
          </select>
        </label>
        <div>
          <strong>{role?.name ?? "Select a role"}</strong>
          <p>
            Granular server-enforced permissions. Student free/paid access
            remains entitlement-based, not an admin role.
          </p>
        </div>
      </div>
      <div className="permission-grid">
        {perms.map((p) => (
          <label key={p.code}>
            <input
              type="checkbox"
              checked={chosen.includes(p.code) || hasWildcard}
              disabled={hasWildcard || busy}
              onChange={(e) =>
                setChosen(
                  e.target.checked
                    ? [...chosen, p.code]
                    : chosen.filter((x) => x !== p.code),
                )
              }
            />
            {p.code}
            <small>{p.name}</small>
          </label>
        ))}
      </div>
      <button
        type="button"
        className="primary"
        disabled={!sel || busy}
        onClick={() => onSave(sel, chosen)}
      >
        Save role permissions
      </button>
    </section>
  );
}

function RatePanel({
  rows,
  busy,
  onSave,
}: {
  rows: RateLimit[];
  busy: boolean;
  onSave: (x: RateLimit) => Promise<void>;
}) {
  const [drafts, setDrafts] = useState<RateLimit[]>(rows);

  useEffect(() => {
    setDrafts(rows);
  }, [rows]);

  const updateField = (
    idx: number,
    field: "requests" | "windowSeconds",
    val: number,
  ) => {
    setDrafts((prev) =>
      prev.map((item, i) =>
        i === idx ? { ...item, [field]: Math.max(0, val) } : item,
      ),
    );
  };

  return (
    <section className="panel">
      {drafts.map((r, i) => (
        <div className="setting-row" key={r.scope}>
          <div>
            <strong>{r.scope}</strong>
            <p>Requests per window (seconds)</p>
          </div>
          <input
            type="number"
            min={0}
            value={r.requests}
            onChange={(e) => updateField(i, "requests", Number(e.target.value))}
          />
          <input
            type="number"
            min={1}
            value={r.windowSeconds}
            onChange={(e) =>
              updateField(i, "windowSeconds", Number(e.target.value))
            }
          />
          <button
            type="button"
            disabled={busy}
            className={r.enabled ? "toggle on" : "toggle"}
            onClick={() => onSave({ ...r, enabled: !r.enabled })}
          >
            {r.enabled ? "ON" : "OFF"}
          </button>
          <button
            type="button"
            className="ghost"
            disabled={busy}
            onClick={() => onSave({ ...r })}
          >
            Save
          </button>
        </div>
      ))}
    </section>
  );
}

function LogPager({total,page,pageSize,onPage,onPageSize}:{total:number;page:number;pageSize:number;onPage:(n:number)=>void;onPageSize:(n:number)=>void}) {
  const pages=Math.max(1,Math.ceil(total/pageSize));
  return <div className="pagination-bar"><span>{total?((page-1)*pageSize+1):0}–{Math.min(page*pageSize,total)} of {total}</span><label>Rows <select value={pageSize} onChange={e=>{onPageSize(Number(e.target.value));onPage(1)}}><option value={5}>5</option><option value={10}>10</option><option value={25}>25</option><option value={50}>50</option></select></label><button className="ghost" disabled={page<=1} onClick={()=>onPage(page-1)}>Previous</button><strong>Page {page} / {pages}</strong><button className="ghost" disabled={page>=pages} onClick={()=>onPage(page+1)}>Next</button></div>;
}
function AuditPanel({ rows,page,pageSize,onPage,onPageSize }: { rows: Audit[];page:number;pageSize:number;onPage:(n:number)=>void;onPageSize:(n:number)=>void }) {
  const visible=rows.slice((page-1)*pageSize,page*pageSize);
  return <section className="panel"><h2>Audit trail</h2><div className="table">{visible.map(x=><div className="tr" key={x.id}><span>{new Date(x.createdAt).toLocaleString()}</span><span><strong>{x.action}</strong><br/>{x.entityType} • {x.actorEmail??"system"}</span><span><details><summary>View change data</summary><pre>{x.afterData??x.beforeData??"No payload recorded"}</pre></details></span></div>)}</div>{rows.length===0&&<p className="muted">No audit events returned.</p>}<LogPager total={rows.length} page={page} pageSize={pageSize} onPage={onPage} onPageSize={onPageSize}/><p className="muted">Showing the latest records returned by the current API limit.</p></section>;
}
function remediation(x:ErrorLog){
  if(x.status===401)return "Authentication expired or missing. Sign in again; if repeated, verify refresh-cookie delivery and API origin/SameSite settings.";
  if(x.status===403)return "Permission denied. Check the admin role's required permission; do not bypass access control.";
  if(x.status===404)return "Resource or API route was not found. Verify the record ID and deployed API version.";
  if(x.status===409)return "State conflict. Reload the record and retry against the latest version.";
  if(x.status===400||x.status===422)return "Request validation failed. Check required fields, UUIDs, enum values and payload format.";
  if(x.status>=500)return "Server-side failure. Inspect backend logs using the correlation ID, verify database/dependency health, then retry after fixing the root cause.";
  return "Review the request and backend logs using the correlation ID before retrying.";
}
function ErrorPanel({ rows,page,pageSize,onPage,onPageSize }: { rows: ErrorLog[];page:number;pageSize:number;onPage:(n:number)=>void;onPageSize:(n:number)=>void }) {
  const visible=rows.slice((page-1)*pageSize,page*pageSize);
  return <section className="panel"><h2>Recent server errors</h2><p className="muted">Suggested next steps are rule-based guidance, not automatic fixes. Apply changes only after confirming the root cause.</p><div className="table">{visible.map(x=><article className="error-log-card" key={x.id}><div className="error-log-meta"><strong>{x.status} · {x.method}</strong><time>{new Date(x.createdAt).toLocaleString()}</time></div><code>{x.path}</code><p>{x.message??"No error message recorded"}</p><details><summary>Suggested diagnosis & resolution</summary><p>{remediation(x)}</p><small>Correlation ID: {x.correlationId??"Not recorded"} · Actor: {x.actorUserId??"System/unknown"}</small></details></article>)}</div>{rows.length===0&&<p className="muted">No recent server errors.</p>}<LogPager total={rows.length} page={page} pageSize={pageSize} onPage={onPage} onPageSize={onPageSize}/></section>;
}
