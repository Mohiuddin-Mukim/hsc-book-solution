import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { authoringApi } from "../api/authoring";
import type { QuestionDetail, QuestionVersionDetail } from "../api/authoringContracts";

interface CommentItem {
  id: string;
  createdAt: string;
  body: string;
}

interface QuestionHistory {
  currentVersionId?: string;
  versions?: QuestionVersionDetail[];
  comments?: CommentItem[];
}

interface DiffResponse {
  stemChanged: boolean;
  marksChanged: boolean;
}
interface LanguageReviewItem {
  questionId: string; questionType: string; chapterCode: string; languageCode: string;
  versionId: string; status: string; versionNo: number; stem: string; marks?: number | null;
}

export default function ReviewQueuePage() {
  const [status, setStatus] = useState("SUBMITTED");
  const [items, setItems] = useState<QuestionDetail[]>([]);
  const [languageItems, setLanguageItems] = useState<LanguageReviewItem[]>([]);
  const [selected, setSelected] = useState<QuestionDetail | null>(null);
  const [history, setHistory] = useState<QuestionHistory | null>(null);
  const [comment, setComment] = useState("");
  const [error, setError] = useState("");
  const [quickBusy, setQuickBusy] = useState("");

  async function load() {
    try {
      const [queueData, languageQueueData] = await Promise.all([
        authoringApi.queue(status),
        authoringApi.languageQueue(status),
      ]);
      setItems(queueData as QuestionDetail[]);
      setLanguageItems(languageQueueData);
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    }
  }

  useEffect(() => {
    void load();
  }, [status]);

  async function open(q: QuestionDetail) {
    setSelected(q);
    try {
      const historyData = await authoringApi.history(q.id);
      setHistory(historyData as QuestionHistory);
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    }
  }

  async function quickAction(q: QuestionDetail, action: "APPROVE" | "PUBLISH") {
    setQuickBusy(q.id); setError("");
    try {
      const updated = action === "APPROVE"
        ? await authoringApi.review(q.id, "APPROVED") as QuestionDetail
        : await authoringApi.publish(q.id) as QuestionDetail;
      if (selected?.id === q.id) {
        setSelected(updated);
        await open(updated);
      }
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setQuickBusy("");
    }
  }

  return (
    <div>
      <div className="page-head">
        <div>
          <span className="eyebrow">REVIEW</span>
          <h1>Review Queue</h1>
          <p>
            Compare versions, leave comments and move content through controlled
            states.
          </p>
        </div>
      </div>
      {error && <div className="error-banner">{error}</div>}
      <div className="review-grid">
        <section className="panel">
          <div className="filters">
            <label>
              Status
              <select
                value={status}
                onChange={(e) => setStatus(e.target.value)}
              >
                <option>SUBMITTED</option>
                <option>CHANGES_REQUESTED</option>
                <option>APPROVED</option>
                <option>PUBLISHED</option>
                <option>ARCHIVED</option>
              </select>
            </label>
          </div>
          <div className="table">
            {items.map((q) => (
              <div
                className={`table-row ${selected?.id === q.id ? "selected" : ""}`}
                key={q.id}
                role="button"
                tabIndex={0}
                onClick={() => void open(q)}
                onKeyDown={(event) => { if (event.key === "Enter" || event.key === " ") void open(q); }}
              >
                <span className="mono">{q.id.slice(0, 8)}…</span>
                <span>{q.questionType}</span>
                <span>{q.chapterCode}</span>
                <span className="badge submitted">{q.status}</span>
                <span className="quick-review-actions" onClick={(event) => event.stopPropagation()}>
                  {q.status === "SUBMITTED" && <button className="ghost" disabled={quickBusy === q.id} onClick={() => void quickAction(q, "APPROVE")}>{quickBusy === q.id ? "Working…" : "Approve"}</button>}
                  {q.status === "APPROVED" && <button className="primary" disabled={quickBusy === q.id} onClick={() => void quickAction(q, "PUBLISH")}>{quickBusy === q.id ? "Working…" : "Publish"}</button>}
                </span>
              </div>
            ))}
          </div>
          {!items.length && (
            <div className="empty">No questions in this queue.</div>
          )}
        </section>
        {selected && (
          <section className="panel">
            <div className="panel-title">
              <div>
                <h2>Review detail</h2>
                <span>{selected.id}</span>
              </div>
              <Link to={`/questions/${selected.id}`}>Open editor</Link>
            </div>
            <div className="review-copy">
              {history?.versions?.map((v, i) => (
                <article key={v.id} className="version-card">
                  <div>
                    <strong>
                      v{v.versionNo} · {v.languageCode}
                    </strong>
                    <span>lock {v.lockVersion}</span>
                  </div>
                  <p>{v.stem}</p>
                  <small>Marks: {v.marks}</small>
                  {i > 0 && history.versions && (
                    <button
                      className="ghost"
                      onClick={async () => {
                        const prevVersion = history.versions?.[i - 1];
                        if (!prevVersion) return;
                        const d = (await authoringApi.diff(
                          selected.id,
                          v.id,
                          prevVersion.id,
                        )) as DiffResponse;
                        alert(
                          `Stem changed: ${d.stemChanged}; marks changed: ${d.marksChanged}`,
                        );
                      }}
                    >
                      Compare with newer
                    </button>
                  )}
                </article>
              ))}
            </div>
            <div className="comments">
              <h3>Reviewer comments</h3>
              {history?.comments?.map((c) => (
                <div className="comment" key={c.id}>
                  <small>{new Date(c.createdAt).toLocaleString()}</small>
                  <p>{c.body}</p>
                </div>
              ))}
              <textarea
                value={comment}
                onChange={(e) => setComment(e.target.value)}
                placeholder="Leave a review comment"
              />
              <button
                className="ghost"
                disabled={!comment.trim()}
                onClick={async () => {
                  await authoringApi.comment(
                    selected.id,
                    comment,
                    history?.currentVersionId,
                  );
                  setComment("");
                  await open(selected);
                }}
              >
                Add comment
              </button>
            </div>
            <div className="actions">
              <button
                className="ghost"
                onClick={async () => {
                  const q = (await authoringApi.review(
                    selected.id,
                    "CHANGES_REQUESTED",
                  )) as QuestionDetail;
                  setSelected(q);
                  await load();
                  await open(q);
                }}
              >
                Request changes
              </button>
              <button
                className="ghost"
                onClick={async () => {
                  const q = (await authoringApi.review(
                    selected.id,
                    "APPROVED",
                  )) as QuestionDetail;
                  setSelected(q);
                  await load();
                  await open(q);
                }}
              >
                Approve
              </button>
              <button
                className="primary"
                onClick={async () => {
                  const q = (await authoringApi.publish(
                    selected.id,
                  )) as QuestionDetail;
                  setSelected(q);
                  await load();
                  await open(q);
                }}
              >
                Publish
              </button>
            </div>
          </section>
        )}
      </div>
      <section className="panel" style={{ marginTop: 20 }}>
        <div className="panel-title">
          <div>
            <h2>Language version review</h2>
            <span>Bangla and English versions are reviewed independently while the other published language remains available.</span>
          </div>
          <span className="badge">{languageItems.length} items</span>
        </div>
        {languageItems.map((item) => (
          <article className="version-card" key={`${item.questionId}-${item.languageCode}-${item.versionId}`}>
            <div className="panel-title">
              <div>
                <strong>{item.languageCode === "bn" ? "Bangla" : "English"} · v{item.versionNo}</strong>
                <span>{item.questionType} · {item.chapterCode} · {item.questionId.slice(0, 8)}</span>
              </div>
              <span className="badge">{item.status}</span>
            </div>
            <p>{item.stem}</p>
            <div className="actions">
              <Link className="ghost" to={`/questions/${item.questionId}?language=${item.languageCode}`}>Open language editor</Link>
              {item.status === "SUBMITTED" && (
                <>
                  <button className="ghost" onClick={async () => { await authoringApi.reviewLanguage(item.questionId, item.versionId, "CHANGES_REQUESTED"); await load(); }}>Request changes</button>
                  <button className="primary" onClick={async () => { await authoringApi.reviewLanguage(item.questionId, item.versionId, "APPROVED"); await load(); }}>Approve language</button>
                </>
              )}
              {item.status === "APPROVED" && (
                <button className="primary" onClick={async () => { await authoringApi.publishLanguage(item.questionId, item.versionId); await load(); }}>Publish language</button>
              )}
            </div>
          </article>
        ))}
        {!languageItems.length && <div className="empty">No language versions in this review state.</div>}
      </section>
    </div>
  );
}