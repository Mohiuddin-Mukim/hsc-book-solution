import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { catalogApi } from "../api/catalog";
import { authoringApi } from "../api/authoring";
import type { QuestionSummary } from "../api/authoringContracts";
import MathText from "../components/MathText";

interface Subject { id: string; code: string; name: string; }
interface Paper { id: string; code: string; name: string; }
interface Chapter { id: string; code: string; title: string; }
interface ApiResponse<T> { content?: T[]; items?: T[]; totalPages?: number; }

function unwrap<T>(value: unknown): T[] {
  const result = value as ApiResponse<T> & T[];
  return Array.isArray(value) ? value : result.content ?? result.items ?? [];
}

function questionLanguage(q: QuestionSummary): string {
  return q.languageCode === "en" ? "en" : "bn";
}

export default function ContentLibraryPage() {
  const [subjects, setSubjects] = useState<Subject[]>([]);
  const [papers, setPapers] = useState<Paper[]>([]);
  const [chapters, setChapters] = useState<Chapter[]>([]);
  const [questions, setQuestions] = useState<QuestionSummary[]>([]);
  const [sid, setSid] = useState("");
  const [pid, setPid] = useState("");
  const [cid, setCid] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const [showUnpublished, setShowUnpublished] = useState(false);
  const [unpublished, setUnpublished] = useState<Awaited<ReturnType<typeof authoringApi.unpublishedContent>>>([]);
  const [publishingId, setPublishingId] = useState("");
  const [bulkPublishing, setBulkPublishing] = useState(false);
  const [bulkSummary, setBulkSummary] = useState("");
  const requestNo = useRef(0);

  useEffect(() => {
    let active = true;
    catalogApi.subjects(0, 100)
      .then((x: unknown) => { if (active) setSubjects(unwrap<Subject>(x)); })
      .catch((e: Error) => { if (active) setError(e.message); });
    return () => { active = false; };
  }, []);

  async function loadUnpublished() {
    setLoading(true); setError(""); setShowUnpublished(true);
    try { setUnpublished(await authoringApi.unpublishedContent()); }
    catch (e) { setError(e instanceof Error ? e.message : String(e)); }
    finally { setLoading(false); }
  }

  async function publishBundle(item: (typeof unpublished)[number]) {
    if (!item.questionVersionId) { setError("This language has no current question version."); return; }
    if (item.solutionId && !item.solutionVersionId) { setError("A solution exists, but this language has no saved solution version. Open the editor and save the matching solution first."); return; }
    if (!window.confirm(`Publish ${item.languageCode.toUpperCase()} question${item.solutionVersionId ? " and solution" : ""}? This makes the selected current versions visible to students.`)) return;
    setPublishingId(item.questionId + item.languageCode); setError("");
    try {
      await authoringApi.publishBundle(item.questionId, item.questionVersionId, item.solutionVersionId);
      await loadUnpublished();
    } catch (e) { setError(e instanceof Error ? e.message : String(e)); }
    finally { setPublishingId(""); }
  }

  async function publishChapter() {
    if (!cid) return;
    let chapterItems: Awaited<ReturnType<typeof authoringApi.unpublishedContent>>;
    try {
      chapterItems = await authoringApi.unpublishedContent(cid);
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
      return;
    }
    const eligible = chapterItems.filter((item) =>
      ["SUBMITTED", "APPROVED", "PUBLISHED"].includes(item.questionLanguageStatus)
    );
    if (!eligible.length) {
      setBulkSummary("এই অধ্যায়ে প্রকাশযোগ্য নতুন ভাষা-ভার্সন পাওয়া যায়নি।");
      return;
    }
    const readyCount = eligible.length;
    if (!window.confirm(
      `এই অধ্যায়ের ${readyCount}টি ভাষা-ভার্সন যাচাই করে Submitted হলে Approve এবং তারপর Publish করা হবে। সংশ্লিষ্ট Solution থাকলে সেটিও একই ভাষায় যাচাই ও Publish হবে। এগোবেন?`
    )) return;

    setBulkPublishing(true); setBulkSummary(""); setError("");
    let published = 0;
    const failures: string[] = [];
    for (const item of eligible) {
      const label = `${item.chapterCode} · ${item.questionId.slice(0, 8)} · ${item.languageCode.toUpperCase()}`;
      try {
        if (!item.questionVersionId) throw new Error("Question version missing");
        if (item.solutionId && !item.solutionVersionId) throw new Error("Matching solution version missing");
        if (item.solutionId && !["SUBMITTED", "APPROVED", "PUBLISHED"].includes(item.solutionLanguageStatus ?? "")) {
          throw new Error(`Solution status ${item.solutionLanguageStatus ?? "unknown"} is not publishable`);
        }
        if (item.questionLanguageStatus === "SUBMITTED") {
          await authoringApi.reviewLanguage(item.questionId, item.questionVersionId, "APPROVED", "Chapter bulk approval");
        }
        if (item.solutionId && item.solutionVersionId && item.solutionLanguageStatus === "SUBMITTED") {
          await authoringApi.reviewSolutionLanguage(item.questionId, item.solutionVersionId, "APPROVED", "Chapter bulk approval");
        }
        await authoringApi.publishBundle(item.questionId, item.questionVersionId, item.solutionVersionId);
        published += 1;
      } catch (e) {
        failures.push(`${label}: ${e instanceof Error ? e.message : String(e)}`);
      }
    }
    setBulkSummary(`${published}/${readyCount}টি ভাষা-ভার্সন প্রকাশিত হয়েছে।${failures.length ? ` ${failures.length}টি ব্যর্থ/স্কিপ হয়েছে: ${failures.slice(0, 5).join(" | ")}` : ""}`);
    setBulkPublishing(false);
    await loadUnpublished();
    if (cid) await pickChapter(cid);
  }

  async function pickSubject(value: string) {
    const request = ++requestNo.current;
    setSid(value); setPid(""); setCid("");
    setPapers([]); setChapters([]); setQuestions([]);
    setLoading(false);
    setError("");
    if (!value) return;
    try {
      const response = await catalogApi.papers(value);
      if (request === requestNo.current) setPapers(unwrap<Paper>(response));
    } catch (e) {
      if (request === requestNo.current) setError(e instanceof Error ? e.message : String(e));
    }
  }

  async function pickPaper(value: string) {
    const request = ++requestNo.current;
    setPid(value); setCid("");
    setChapters([]); setQuestions([]);
    setLoading(false);
    setError("");
    if (!value) return;
    try {
      const response = await catalogApi.chapters(value);
      if (request === requestNo.current) setChapters(unwrap<Chapter>(response));
    } catch (e) {
      if (request === requestNo.current) setError(e instanceof Error ? e.message : String(e));
    }
  }

  async function pickChapter(value: string) {
    const request = ++requestNo.current;
    setCid(value); setQuestions([]);
    setError("");
    if (!value) return;
    setLoading(true);
    try {
      const first = await catalogApi.questions(value, 0, 100) as ApiResponse<QuestionSummary>;
      const all = unwrap<QuestionSummary>(first);
      const totalPages = Math.max(1, first.totalPages ?? 1);
      for (let page = 1; page < totalPages; page += 1) {
        if (request !== requestNo.current) return;
        const next = await catalogApi.questions(value, page, 100);
        all.push(...unwrap<QuestionSummary>(next));
      }
      if (request === requestNo.current) setQuestions(all);
    } catch (e) {
      if (request === requestNo.current) setError(e instanceof Error ? e.message : String(e));
    } finally {
      if (request === requestNo.current) setLoading(false);
    }
  }

  return (
    <div className="content-library">
      <div className="page-head">
        <div>
          <span className="eyebrow">CONTENT</span>
          <h1>Content Library</h1>
          <p>Find a question by its actual statement, inspect its status and open the matching language version for editing.</p>
        </div>
        <div className="actions">
          <button className={showUnpublished ? "primary" : "ghost"} onClick={() => void loadUnpublished()}>Unpublished questions</button>
          <Link className="primary" to="/questions/new">+ New question</Link>
        </div>
      </div>
      {error && <div className="error-banner">{error}</div>}
      {showUnpublished && (
        <div className="panel">
          <div className="panel-title">
            <div><h2>Unpublished question / solution versions</h2><span>{unpublished.length} language entries · questions or matching solutions awaiting publication</span></div>
            <button className="ghost" onClick={() => setShowUnpublished(false)}>Close</button>
          </div>
          {loading ? <div className="empty">Loading unpublished versions…</div> : unpublished.length === 0 ? (
            <div className="empty">All current language versions are published.</div>
          ) : <div className="content-question-list">
            {unpublished.map((item) => {
              const key = item.questionId + item.languageCode;
              const canPublish = ["SUBMITTED", "APPROVED", "PUBLISHED"].includes(item.questionLanguageStatus)
                && (!item.solutionId || (!!item.solutionVersionId && ["SUBMITTED", "APPROVED", "PUBLISHED"].includes(item.solutionLanguageStatus ?? "")));
              return <article className="content-question-card" key={key}>
                <div className="content-question-main">
                  <div className="content-question-meta">
                    <span className="badge">{item.questionType}</span><span className="badge">{item.languageCode.toUpperCase()}</span>
                    <span className="badge">Question: {item.questionLanguageStatus}</span>
                    <span className="badge">Solution: {item.solutionLanguageStatus ?? (item.solutionId ? "VERSION MISSING" : "NOT CREATED")}</span>
                    <span className="muted">{item.chapterCode}</span>
                  </div>
                  <div className="content-question-stem">{item.stem ? <MathText text={item.stem} /> : <span className="muted">Question text unavailable</span>}</div>
                  <small className="mono content-question-id">{item.questionId}</small>
                </div>
                <div className="content-question-actions">
                  <Link className="ghost" to={`/questions/${item.questionId}?language=${item.languageCode}`}>Open editor</Link>
                  <button className="primary" disabled={!canPublish || publishingId === key} onClick={() => void publishBundle(item)}>
                    {publishingId === key ? "Publishing…" : item.solutionId ? "Publish question + solution" : "Publish question"}
                  </button>
                </div>
                {!canPublish && <small className="muted">Submit/review the current version first, and save a matching solution version if one is missing.</small>}
              </article>;
            })}
          </div>}
        </div>
      )}
      <div className="panel">
        <div className="filters three">
          <label>Subject
            <select value={sid} onChange={(e) => void pickSubject(e.target.value)}>
              <option value="">Select subject</option>
              {subjects.map((s) => <option key={s.id} value={s.id}>{s.code} — {s.name}</option>)}
            </select>
          </label>
          <label>Paper
            <select value={pid} onChange={(e) => void pickPaper(e.target.value)} disabled={!sid}>
              <option value="">Select paper</option>
              {papers.map((p) => <option key={p.id} value={p.id}>{p.code} — {p.name}</option>)}
            </select>
          </label>
          <label>Chapter
            <select value={cid} onChange={(e) => void pickChapter(e.target.value)} disabled={!pid}>
              <option value="">Select chapter</option>
              {chapters.map((c) => <option key={c.id} value={c.id}>{c.code} — {c.title}</option>)}
            </select>
          </label>
        </div>
      </div>

      <div className="panel">
        <div className="panel-title">
          <div><h2>Questions</h2><span>{questions.length} loaded · select a card to edit the saved version</span></div>
          <div className="actions">
            {loading && <span className="muted">Loading…</span>}
            <button className="primary" disabled={!cid || bulkPublishing || loading} onClick={() => void publishChapter()}>
              {bulkPublishing ? "Publishing chapter…" : "Publish entire chapter"}
            </button>
          </div>
        </div>
        {bulkSummary && <div className="chapter-bulk-summary">{bulkSummary}</div>}
        {!cid ? (
          <div className="empty">Select a subject, paper and chapter to browse its questions.</div>
        ) : loading ? (
          <div className="empty">Loading questions…</div>
        ) : questions.length === 0 ? (
          <div className="empty">No questions found in this chapter.</div>
        ) : (
          <div className="content-question-list">
            {questions.map((q, index) => (
              <article className="content-question-card" key={q.id}>
                <div className="content-question-main">
                  <div className="content-question-meta">
                    <span className="badge">{q.questionType}</span>
                    <span className={`badge ${String(q.status).toLowerCase()}`}>{q.status}</span>
                    <span className="muted">#{index + 1}</span>
                    {q.versionNo != null && <span className="muted">v{q.versionNo}</span>}
                    {q.languageCode && <span className="muted">{q.languageCode.toUpperCase()}</span>}
                    {q.marks != null && <span className="muted">{q.marks} marks</span>}
                    {q.hasSolution && <span className="content-solution-indicator">Solution available</span>}
                  </div>
                  <div className="content-question-stem">
                    {q.stemPreview ? <MathText text={q.stemPreview} /> : <span className="muted">Question text is not available for the current version.</span>}
                  </div>
                  <small className="mono content-question-id">{q.id}</small>
                </div>
                <div className="content-question-actions">
                  <Link className="primary" to={`/questions/${q.id}${q.languageCode ? `?language=${questionLanguage(q)}` : ""}`}>
                    Edit question
                  </Link>
                  <Link className="ghost" to={`/questions/${q.id}?language=en`}>English</Link>
                  <Link className="ghost" to={`/questions/${q.id}?language=bn`}>বাংলা</Link>
                </div>
              </article>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
