import { useEffect, useMemo, useState } from "react";
import { auditDetails, type AuditDetail } from "../api/system";
export default function AuditLogPage() {
  const [rows, setRows] = useState<AuditDetail[]>([]),
    [action, setAction] = useState(""),
    [entity, setEntity] = useState(""),
    [error, setError] = useState(""),
    [busy, setBusy] = useState(false),
    [page, setPage] = useState(1),
    [pageSize, setPageSize] = useState(25);
  const pages = Math.max(1, Math.ceil(rows.length / pageSize));
  const visible = useMemo(
    () => rows.slice((page - 1) * pageSize, page * pageSize),
    [rows, page, pageSize],
  );
  function pretty(raw?: string) {
    if (!raw) return "—";
    try {
      return JSON.stringify(JSON.parse(raw), null, 2);
    } catch {
      return raw;
    }
  }
  async function load() {
    setBusy(true);
    setPage(1);
    setError("");
    try {
      setRows(
        await auditDetails(300, action || undefined, entity || undefined),
      );
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy(false);
    }
  }
  useEffect(() => {
    void load();
  }, []);
  return (
    <div>
      <header className="page-head">
        <div>
          <span className="eyebrow">SECURITY & GOVERNANCE</span>
          <h1>Audit Log</h1>
          <p>
            Immutable activity history for administrative and content
            operations.
          </p>
        </div>
        <button className="ghost" onClick={() => void load()}>
          {busy ? "Loading…" : "Refresh"}
        </button>
      </header>
      {error && <div className="error-banner">{error}</div>}
      <section className="panel">
        <div className="filters two">
          <label>
            Action
            <select value={action} onChange={(e) => setAction(e.target.value)}>
              <option value="">All actions</option>
              {[
                "CONTENT_CREATE",
                "CONTENT_UPDATE",
                "CONTENT_ARCHIVE",
                "CONTENT_RESTORE",
                "ROLE_CHANGE",
                "USER_CREATE",
                "DEVICE_RESET",
                "BOOK_COVER_UPDATE",
                "PAPER_COVER_UPDATE",
                "CHAPTER_COVER_UPDATE",
              ].map((x) => (
                <option key={x}>{x}</option>
              ))}
            </select>
          </label>
          <label>
            Entity
            <select value={entity} onChange={(e) => setEntity(e.target.value)}>
              <option value="">All entities</option>
              {[
                "QUESTION",
                "CHAPTER",
                "PAPER",
                "BOOK",
                "APP_USER",
                "DEVICE",
                "SUBJECT",
                "TAG",
              ].map((x) => (
                <option key={x}>{x}</option>
              ))}
            </select>
          </label>
          <button onClick={() => void load()}>Apply filters</button>
        </div>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>When</th>
                <th>Actor / role</th>
                <th>Action</th>
                <th>Target</th>
                <th>Changes / details</th>
              </tr>
            </thead>
            <tbody>
              {visible.map((x) => (
                <tr key={x.id}>
                  <td>{new Date(x.createdAt).toLocaleString()}</td>
                  <td>
                    {x.actorName || x.actorEmail || "System"}
                    <br />
                    <small>{(x.actorRoles ?? []).join(", ")}</small>
                  </td>
                  <td>
                    <strong>{x.action}</strong>
                  </td>
                  <td>
                    {x.entityType}
                    <br />
                    <small>{x.entityId ?? "—"}</small>
                  </td>
                  <td>
                    <details>
                      <summary>View JSON</summary>
                      <pre>
                        {JSON.stringify(
                          {
                            before: pretty(x.beforeData),
                            after: pretty(x.afterData),
                            correlationId: x.correlationId,
                          },
                          null,
                          2,
                        )}
                      </pre>
                    </details>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {rows.length === 0 && !busy && (
          <p className="muted">No audit records match this filter.</p>
        )}
        <div className="pagination-bar">
          <span>
            Showing {rows.length ? (page - 1) * pageSize + 1 : 0}–
            {Math.min(page * pageSize, rows.length)} of {rows.length} loaded
            records
          </span>
          <label>
            Rows{" "}
            <select
              value={pageSize}
              onChange={(e) => {
                setPageSize(Number(e.target.value));
                setPage(1);
              }}
            >
              <option value={10}>10</option>
              <option value={25}>25</option>
              <option value={50}>50</option>
              <option value={100}>100</option>
            </select>
          </label>
          <button
            className="ghost"
            disabled={page <= 1}
            onClick={() => setPage((p) => p - 1)}
          >
            Previous
          </button>
          <strong>
            Page {page} / {pages}
          </strong>
          <button
            className="ghost"
            disabled={page >= pages}
            onClick={() => setPage((p) => p + 1)}
          >
            Next
          </button>
        </div>
        <p className="muted">
          The current API returns at most 300 matching records per request;
          pagination here organizes the loaded result set.
        </p>
      </section>
    </div>
  );
}
