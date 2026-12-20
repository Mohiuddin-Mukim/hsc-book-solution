import { useMemo, useState } from "react";
import { chapterPackageApi, type PackageMode } from "../api/chapterPackages";

const examplePackage = {
  schemaVersion: "2.0",
  packageType: "HSC_CHAPTER_PACKAGE",
  chapterId: "REPLACE_WITH_CHAPTER_UUID",
  chapter: { titleBn: "অধ্যায়ের বাংলা নাম", titleEn: "Chapter title in English" },
  metadata: { subject: "Higher Mathematics", languageVersions: ["BN", "EN"], batch: "part-01" },
  blocks: [{
    externalId: "HM-CH01-WORKED-EXAMPLE-01",
    blockType: "WORKED_EXAMPLE",
    title: "Worked Example 1",
    numberLabel: "উদাহরণ ১ / Example 1",
    displayOrder: 1,
    metadata: { titleBn: "সমাধানসহ উদাহরণ", titleEn: "Worked example" },
    items: [{
      externalId: "HM-CH01-Q-001",
      nodeType: "QUESTION",
      numberLabel: "১",
      question: {
        externalId: "HM-CH01-Q-001",
        questionType: "NUMERICAL",
        languageCode: "BN",
        stem: "যদি \\(f(x)=x^2+3x\\) হয়, তবে \\(f'(x)\\) নির্ণয় কর।",
        marks: 2,
        sourceLabel: "Textbook",
        sourceYear: 2025,
        sourceTag: "NCTB textbook",
        boardYears: [],
        solution: { summary: "ধাপে ধাপে অন্তরীকরণ।", steps: [
          { title: "ধাপ ১", body: "\\(f'(x)=2x+3\\)" }
        ]},
        translations: [{
          languageCode: "EN",
          stem: "If \\(f(x)=x^2+3x\\), find \\(f'(x)\\).",
          marks: 2,
          solution: { summary: "Differentiate term by term.", steps: [
            { title: "Step 1", body: "\\(f'(x)=2x+3\\)" }
          ]}
        }]
      }
    }]
  }]
};

type Result = Record<string, unknown>;

export default function ChapterPackageImportPanel() {
  const [chapterId, setChapterId] = useState("");
  const [mode, setMode] = useState<PackageMode>("CREATE_ONLY");
  const [jsonText, setJsonText] = useState(JSON.stringify(examplePackage, null, 2));
  const [file, setFile] = useState<File | null>(null);
  const [inputMode, setInputMode] = useState<"json" | "zip">("json");
  const [submitForReview, setSubmitForReview] = useState(true);
  const [idempotencyKey, setIdempotencyKey] = useState("chapter-part-01");
  const [validation, setValidation] = useState<Result | null>(null);
  const [result, setResult] = useState<Result | null>(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  const parsed = useMemo(() => {
    if (inputMode !== "json") return null;
    try { return JSON.parse(jsonText) as unknown; } catch { return null; }
  }, [jsonText, inputMode]);

  const normalizedPackage = useMemo(() => {
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) return parsed;
    return { ...(parsed as Record<string, unknown>), chapterId: chapterId.trim() };
  }, [parsed, chapterId]);
  const validationErrors = Array.isArray(validation?.errors) ? validation.errors as Array<Record<string, unknown>> : [];
  const validationWarnings = Array.isArray(validation?.warnings) ? validation.warnings as Array<Record<string, unknown>> : [];

  async function validate() {
    setError(""); setResult(null); setValidation(null); setBusy(true);
    try {
      if (!chapterId.trim()) throw new Error("Chapter UUID দিন।");
      if (inputMode === "json") {
        if (!parsed) throw new Error("JSON syntax ঠিক করুন।");
        setValidation(await chapterPackageApi.validate(chapterId.trim(), normalizedPackage));
      } else {
        if (!file) throw new Error("একটি ZIP package নির্বাচন করুন।");
        setValidation(await chapterPackageApi.validateZip(chapterId.trim(), file));
      }
    } catch (e) { setError(e instanceof Error ? e.message : "Validation failed"); }
    finally { setBusy(false); }
  }

  async function importBatch() {
    setError(""); setBusy(true);
    try {
      if (!chapterId.trim() || !idempotencyKey.trim()) throw new Error("Chapter UUID এবং unique batch idempotency key আবশ্যক।");
      if (validation?.valid !== true) throw new Error("Import-এর আগে current package validate করুন।");
      const imported = inputMode === "json"
        ? await chapterPackageApi.import(chapterId.trim(), normalizedPackage, mode, submitForReview, idempotencyKey.trim())
        : file ? await chapterPackageApi.importZip(chapterId.trim(), file, mode, submitForReview, idempotencyKey.trim())
          : (() => { throw new Error("ZIP নির্বাচন করুন।"); })();
      setResult(imported);
    } catch (e) { setError(e instanceof Error ? e.message : "Import failed"); }
    finally { setBusy(false); }
  }

  return <section className="panel">
    <div className="panel-title"><div><h2>Chapter Package Import · Bilingual</h2>
      <span>বড় chapter-কে block বা subsection অনুযায়ী ছোট batch-এ import করুন।</span></div></div>
    <div className="notice" style={{ marginBottom: 14 }}>
      <strong>Workflow:</strong> Chapter UUID দিন → JSON/ZIP validate করুন → preview errors ঠিক করুন → import করুন।
      Import শেষে এই নির্দেশনা অনুসরণ করুন: “Now review imported items in Draft/Pending Approval”. Review Queue-তে গিয়ে প্রতিটি language version ও solution পরীক্ষা করুন।
    </div>
    {error && <div className="error-banner">{error}</div>}
    <div className="filters three">
      <label>Chapter UUID<input value={chapterId} onChange={e => { setChapterId(e.target.value); setValidation(null); setResult(null); }} placeholder="Existing chapter UUID" /></label>
      <label>Batch mode<select value={mode} onChange={e => { setMode(e.target.value as PackageMode); setValidation(null); setResult(null); }}>
        <option value="CREATE_ONLY">CREATE_ONLY · new blocks only</option>
        <option value="UPDATE_AS_NEW_VERSION">UPDATE_AS_NEW_VERSION · merge/append</option>
        <option value="SKIP_DUPLICATES">SKIP_DUPLICATES · skip existing block/items</option>
      </select></label>
      <label>Idempotency key<input value={idempotencyKey} onChange={e => setIdempotencyKey(e.target.value)} placeholder="unique-chapter-part-key" /></label>
    </div>
    <div className="actions" style={{ margin: "12px 0" }}>
      <button className={inputMode === "json" ? "primary" : "ghost"} onClick={() => { setInputMode("json"); setValidation(null); setResult(null); }}>Paste JSON</button>
      <button className={inputMode === "zip" ? "primary" : "ghost"} onClick={() => { setInputMode("zip"); setValidation(null); setResult(null); }}>ZIP + media</button>
      <label className="muted"><input type="checkbox" checked={submitForReview} onChange={e => setSubmitForReview(e.target.checked)} /> Submit imported blocks/questions for review</label>
    </div>
    {inputMode === "json"
      ? <textarea className="large" value={jsonText} onChange={e => { setJsonText(e.target.value); setValidation(null); setResult(null); }} spellCheck={false} />
      : <label>Chapter package ZIP<input type="file" accept=".zip" onChange={e => { setFile(e.target.files?.[0] ?? null); setValidation(null); setResult(null); }} /></label>}
    <div className="actions" style={{ marginTop: 12 }}>
      <button className="ghost" disabled={busy || (inputMode === "json" ? !parsed : !file)} onClick={validate}>{busy ? "Working…" : "Validate package"}</button>
      <button className="primary" disabled={busy || validation?.valid !== true} onClick={importBatch}>Import this batch</button>
    </div>
    {validation && <div style={{ marginTop: 16 }}>
      <h3>Validation {validation.valid === true ? "passed" : "needs fixes"}</h3>
      <p>{String(validation.blockCount ?? "—")} blocks · {String(validation.itemCount ?? "—")} items</p>
      {validationErrors.map((x, i) => <div className="error-banner" key={i}>{String(x.path ?? "")}: {String(x.message ?? x.code ?? "Invalid item")}</div>)}
      {validationWarnings.map((x, i) => <div className="warning" key={i}>{String(x.path ?? "")}: {String(x.message ?? "Warning")}</div>)}
      {validation.valid === true && <p className="success-text">Validation ঠিক আছে। এখন Import this batch চাপুন।</p>}
    </div>}
    {chapterId.trim() && <p className="muted" style={{ marginTop: 10 }}><a href={`/chapters/${encodeURIComponent(chapterId.trim())}/builder`}>Open this chapter in Chapter Content Builder →</a> · block title/metadata edit, ordering, approval and publish.</p>}
    {result && <div className="notice" style={{ marginTop: 16 }}>
      <h3>Batch imported</h3>
      <p>Blocks: {String(result.createdBlocks ?? 0)} new · {String(result.updatedBlocks ?? 0)} updated · {String(result.skippedBlocks ?? 0)} skipped</p>
      <p>Items: {String(result.createdItems ?? 0)} new · {String(result.updatedItems ?? 0)} updated · {String(result.skippedItems ?? 0)} skipped</p>
      <p>Questions: {String(result.createdQuestions ?? 0)} created · {String(result.updatedQuestions ?? 0)} updated · {String(result.skippedQuestions ?? 0)} skipped</p>
      <strong>এখন কী করবেন?</strong>
      <p>Now review imported items in Draft/Pending Approval. Review Queue / Question Editor খুলে EN ও BN আলাদাভাবে preview করুন, math formatting ও solution যাচাই করে Approve করুন। তারপর Content Library থেকে approved language versions publish করুন। পরের batch import করতে নতুন idempotency key ব্যবহার করুন।</p>
    </div>}
  </section>;
}
