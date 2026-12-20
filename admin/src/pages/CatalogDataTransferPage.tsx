import { useEffect, useState } from "react";
import { authStore } from "../auth/authStore";
import { catalogTransferApi, type TransferFilters, type TransferResult } from "../api/catalogTransfer";

const MAX_FILE_BYTES = 30 * 1024 * 1024;

export default function CatalogDataTransferPage() {
  const [filters, setFilters] = useState<TransferFilters>({ subjects: [], papers: [], authors: [] });
  const [subjectId, setSubjectId] = useState("");
  const [paperId, setPaperId] = useState("");
  const [author, setAuthor] = useState("");
  const [file, setFile] = useState<File | null>(null);
  const [json, setJson] = useState("");
  const [preview, setPreview] = useState<TransferResult | null>(null);
  const [result, setResult] = useState<TransferResult | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const canImport = authStore.has("CONTENT_CREATE") && authStore.has("CONTENT_EDIT");

  useEffect(() => {
    void catalogTransferApi.filters().then(data => {
      setFilters(data);
      if (data.subjects.length) setSubjectId(data.subjects[0].id);
    }).catch(e => setError(e instanceof Error ? e.message : "Unable to load catalog filters."));
  }, []);

  useEffect(() => {
    if (!subjectId) return;
    void catalogTransferApi.filters(subjectId).then(data => {
      setFilters(old => ({ ...old, papers: data.papers, authors: data.authors }));
      setPaperId(""); setAuthor("");
    }).catch(e => setError(e instanceof Error ? e.message : "Unable to load subject filters."));
  }, [subjectId]);

  async function exportData() {
    setError(""); setNotice(""); setBusy(true);
    try {
      const { blob, filename } = await catalogTransferApi.exportJson(subjectId, paperId || undefined, author || undefined);
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a"); a.href = url; a.download = filename;
      document.body.appendChild(a); a.click(); a.remove();
      window.setTimeout(() => URL.revokeObjectURL(url), 1000);
      setNotice("JSON export downloaded. Keep this file as your deployment backup.");
    } catch (e) { setError(e instanceof Error ? e.message : "Export failed."); }
    finally { setBusy(false); }
  }

  async function selectFile(next: File | null) {
    setFile(next); setJson(""); setPreview(null); setResult(null); setError("");
    if (!next) return;
    if (!next.name.toLowerCase().endsWith(".json")) { setError("Please choose a .json catalog snapshot file."); setFile(null); return; }
    if (next.size > MAX_FILE_BYTES) { setError("File is larger than 30 MB. Export a smaller subject/paper dataset."); setFile(null); return; }
    try { setJson(await next.text()); }
    catch { setError("Could not read the selected JSON file."); setFile(null); }
  }

  async function validateImport() {
    setError(""); setNotice(""); setBusy(true); setPreview(null); setResult(null);
    try {
      JSON.parse(json);
      const data = await catalogTransferApi.importJson(json, true);
      setPreview(data); setNotice(data.message || "Validation passed. No data has been changed.");
    } catch (e) { setError(e instanceof Error ? e.message : "JSON validation failed."); }
    finally { setBusy(false); }
  }

  async function commitImport() {
    if (!preview?.valid || !json || !canImport) return;
    if (!window.confirm("Restore this dataset into the current database? Matching IDs will be updated; new IDs will be inserted. This operation is transactional and cannot be automatically undone.")) return;
    setError(""); setNotice(""); setBusy(true);
    try {
      const data = await catalogTransferApi.importJson(json, false);
      setResult(data); setPreview(null); setNotice(data.message || "Import completed.");
    } catch (e) { setError(e instanceof Error ? e.message : "Import failed. The transaction was rolled back."); }
    finally { setBusy(false); }
  }

  return <div>
    <div className="page-head"><div><span className="eyebrow">CATALOG BACKUP & RESTORE</span><h1>JSON Data Transfer</h1><p>Export or restore bilingual subject, paper, author and complete chapter content datasets.</p></div></div>
    {error && <div className="error-banner">{error}</div>}
    {notice && <div className="success-banner" role="status">{notice}</div>}

    <section className="panel">
      <div className="panel-title"><div><h2>1. Export catalog JSON</h2><span>Choose a subject and optionally narrow the export by paper and textbook/reference author.</span></div></div>
      <div className="filters three">
        <label>Subject<select value={subjectId} onChange={e => setSubjectId(e.target.value)}><option value="">Choose subject</option>{filters.subjects.map(s => <option key={s.id} value={s.id}>{s.name} ({s.code})</option>)}</select></label>
        <label>Paper<select value={paperId} onChange={e => setPaperId(e.target.value)}><option value="">All papers</option>{filters.papers.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}</select></label>
        <label>Author<select value={author} onChange={e => setAuthor(e.target.value)}><option value="">All authors</option>{filters.authors.map(a => <option key={a} value={a}>{a}</option>)}</select></label>
      </div>
      <div className="actions"><button className="primary" disabled={!subjectId || busy} onClick={() => void exportData()}>{busy ? "Preparing…" : "Download JSON export"}</button><a href="/templates/catalog-snapshot-example.json" download>Download example JSON</a><span className="muted">Includes EN + BN versions, books, editions, chapters, blocks, nested items, questions, solutions, options, tags, source/year and board links.</span></div>
    </section>

    <section className="panel">
      <div className="panel-title"><div><h2>2. Import / restore JSON</h2><span>Validate first. The database is not changed until you confirm Import.</span></div></div>
      {!canImport && <p className="warning">Your account has read-only catalog access. An administrator with CONTENT_CREATE and CONTENT_EDIT permissions is required to restore data.</p>}
      <label>Catalog snapshot JSON<input type="file" accept=".json,application/json" disabled={!canImport || busy} onChange={e => void selectFile(e.target.files?.[0] ?? null)} /></label>
      {file && <p className="muted">Selected: {file.name} · {(file.size / 1024).toFixed(1)} KB</p>}
      <div className="actions"><button className="primary" disabled={!json || !canImport || busy} onClick={() => void validateImport()}>{busy ? "Validating…" : "Validate JSON (dry run)"}</button><button className="ghost" disabled={!preview?.valid || busy || !canImport} onClick={() => void commitImport()}>Import validated dataset</button></div>
      {preview && <div className="panel nested-panel"><h3>Validation summary</h3><p><strong>{preview.totalRows ?? 0}</strong> rows checked. No database changes have been made.</p><CountTable counts={preview.rowCounts ?? {}} /><ul>{(preview.warnings ?? []).map(w => <li key={w}>{w}</li>)}</ul></div>}
      {result && <div className="panel nested-panel"><h3>Import result</h3><p>{result.message}</p><div className="filters three"><div><strong>{result.totalCreated ?? 0}</strong><small>Created</small></div><div><strong>{result.totalUpdated ?? 0}</strong><small>Updated</small></div><div><strong>{result.totalSkipped ?? 0}</strong><small>Skipped / unchanged</small></div></div><CountTable counts={result.created ?? {}} title="Created by table" /><CountTable counts={result.updated ?? {}} title="Updated by table" /><CountTable counts={result.skipped ?? {}} title="Skipped by table" />{((result.mediaAssetsMissing ?? 0) > 0 || (result.mediaAttachmentsSkipped ?? 0) > 0) && <p className="warning">{result.mediaAssetsMissing ?? 0} referenced media assets were not found in the destination; {result.mediaAttachmentsSkipped ?? 0} media attachment rows were skipped. Re-upload those media files in Media Library and relink them.</p>}</div>}
    </section>

    <section className="panel"><h2>What is included / important notes</h2><ul>
      <li>Preserves source UUIDs and parent-child relationships so repeated imports are idempotent for the same dataset.</li>
      <li>Question and solution language versions, publication pointers, review status, MCQ options/explanations, solution steps, content blocks/items, board/year metadata, classifications and tags are included.</li>
      <li>Creator user IDs are cleared during restore because user accounts may differ between environments.</li>
      <li>Media binaries are not embedded in JSON. Restore media files separately or keep matching media assets available in the target environment.</li>
      <li>Import is one database transaction: a relational or database constraint error rolls back the entire dataset rather than leaving a partial restore.</li>
      <li>Author filtering reads book metadata fields: author, authorName, writer or authors. Chapter content is scoped to the selected paper because the current database has no separate book-to-chapter ownership table.</li>
    </ul></section>
  </div>;
}

function CountTable({ counts, title = "Rows by table" }: { counts: Record<string, number>; title?: string }) {
  const entries = Object.entries(counts).filter(([, n]) => n > 0);
  if (!entries.length) return null;
  return <div className="table" style={{ marginTop: 12 }}><strong>{title}</strong>{entries.map(([name, count]) => <div className="table-row" key={name}><span>{name}</span><strong>{count}</strong></div>)}</div>;
}
