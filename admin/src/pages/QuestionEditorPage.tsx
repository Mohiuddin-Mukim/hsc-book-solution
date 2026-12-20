import { useEffect, useMemo, useState } from "react";
import { useNavigate, useParams, useSearchParams } from "react-router-dom";
import { catalogApi } from "../api/catalog";
import { authoringApi } from "../api/authoring";
import { chapterContentApi, type ChapterTree } from "../api/chapterContent";
import MediaUploader from "../components/MediaUploader";
import MathText from "../components/MathText";
import type { QuestionDetail, SolutionStep, McqOption, SolutionVersionDetail } from "../api/authoringContracts";

interface Subject {
  id: string;
  name: string;
  code: string;
  displayOrder: number;
  active: boolean;
}

interface Paper {
  id: string;
  name: string;
  code: string;
  displayOrder: number;
}

interface Chapter {
  id: string;
  title: string;
  code: string;
  displayOrder: number;
}

interface SolutionDetailState {
  id: string;
  status: string;
  currentVersionId?: string;
  publishedVersionId?: string | null;
  version?: SolutionVersionDetail | null;
}

interface ApiResponse<T> {
  content?: T[];
  items?: T[];
}

function latexWarning(s: string): string {
  const dollars = (s.match(/\$/g) || []).length;
  const opens = (s.match(/\\\(/g) || []).length;
  const closes = (s.match(/\\\)/g) || []).length;
  return dollars % 2 !== 0 || opens !== closes
    ? "Possible LaTeX delimiter mismatch — preview carefully."
    : "";
}

export default function QuestionEditorPage() {
  const { id } = useParams();
  const editing = Boolean(id);
  const nav = useNavigate();
  const [searchParams] = useSearchParams();
  const requestedLanguage = searchParams.get("language");

  const [subjects, setSubjects] = useState<Subject[]>([]);
  const [papers, setPapers] = useState<Paper[]>([]);
  const [chapters, setChapters] = useState<Chapter[]>([]);
  const [chapterTree, setChapterTree] = useState<ChapterTree | null>(null);
  const [targetBlockId, setTargetBlockId] = useState("");
  const [newBlockType, setNewBlockType] = useState("EXERCISE");
  const [newBlockTitle, setNewBlockTitle] = useState("");
  const [createBlockFirst, setCreateBlockFirst] = useState(false);

  const [chapterId, setChapterId] = useState("");
  const [type, setType] = useState("CQ");
  const [difficulty, setDifficulty] = useState("MEDIUM");
  const [lang, setLang] = useState(requestedLanguage === "en" ? "en" : "bn");
  const [stem, setStem] = useState("");
  const [marks, setMarks] = useState("2");
  const [finalAnswer, setFinalAnswer] = useState("");
  const [sourceLabel, setSourceLabel] = useState("");
  const [sourceYear, setSourceYear] = useState("");

  const [question, setQuestion] = useState<QuestionDetail | null>(null);
  const [referenceVersion, setReferenceVersion] = useState<QuestionDetail["version"]>(null);
  const [history, setHistory] = useState<{ versions: Array<{ id: string; versionNo: number; languageCode: string; stem: string; marks?: number | null }> } | null>(null);
  const [solutionSummary, setSolutionSummary] = useState("");
  const [solutionFinalAnswer, setSolutionFinalAnswer] = useState("");
  const [languageState, setLanguageState] = useState<{
    languageCode: string;
    currentVersionId?: string | null;
    publishedVersionId?: string | null;
    status: string;
    currentVersionNo?: number | null;
    publishedVersionNo?: number | null;
    solutionCurrentVersionId?: string | null;
    solutionPublishedVersionId?: string | null;
    solutionStatus?: string | null;
  } | null>(null);
  const [solution, setSolution] = useState<SolutionDetailState | null>(null);
  const [steps, setSteps] = useState<SolutionStep[]>([]);
  const [saving, setSaving] = useState(false);
  const [editorReady, setEditorReady] = useState(!editing);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  const [mcqOptions, setMcqOptions] = useState<McqOption[]>([]);
  const [mcqExplanation, setMcqExplanation] = useState("");
  const [tagCode, setTagCode] = useState("");
  const [tagLabel, setTagLabel] = useState("");

  const [subjectId, setSubjectId] = useState("");
  const [paperId, setPaperId] = useState("");

  const draftKey = editing
    ? `hsc-draft-question-${id}`
    : "hsc-new-question-draft";

  useEffect(() => {
    if (requestedLanguage === "bn" || requestedLanguage === "en") setLang(requestedLanguage);
  }, [requestedLanguage]);

  useEffect(() => {
    catalogApi
      .subjects()
      .then((x: unknown) => {
        const res = x as ApiResponse<Subject>;
        setSubjects(res.content ?? res.items ?? (x as Subject[]) ?? []);
      })
      .catch((e: Error) => setError(e.message));
  }, [id, draftKey]);

  useEffect(() => {
    let active = true;
    setPapers([]);
    if (subjectId) {
      catalogApi
        .papers(subjectId)
        .then((x: unknown) => {
          if (!active) return;
          const res = x as ApiResponse<Paper>;
          setPapers(res.content ?? res.items ?? (x as Paper[]) ?? []);
        })
        .catch((e: Error) => {
          if (active) setError(e.message);
        });
    }
    return () => {
      active = false;
    };
  }, [subjectId]);

  useEffect(() => {
    let active = true;
    setChapters([]);
    if (paperId) {
      catalogApi
        .chapters(paperId)
        .then((x: unknown) => {
          if (!active) return;
          const res = x as ApiResponse<Chapter>;
          setChapters(res.content ?? res.items ?? (x as Chapter[]) ?? []);
        })
        .catch((e: Error) => {
          if (active) setError(e.message);
        });
    }
    return () => {
      active = false;
    };
  }, [paperId]);

  useEffect(() => {
    let active = true;
    setChapterTree(null);
    setTargetBlockId("");
    setCreateBlockFirst(false);
    if (chapterId) {
      chapterContentApi
        .tree(chapterId)
        .then((tree) => {
          if (active) {
            setChapterTree(tree);
            setTargetBlockId(tree.blocks[0]?.id ?? "");
          }
        })
        .catch((e) => {
          if (active) setError(`Could not load chapter blocks: ${e instanceof Error ? e.message : String(e)}`);
        });
    }
    return () => {
      active = false;
    };
  }, [chapterId]);

  useEffect(() => {
    const raw = localStorage.getItem(draftKey);
    if (raw && !editing) {
      try {
        const d = JSON.parse(raw);
        setChapterId(d.chapterId ?? "");
        setType(d.type ?? "CQ");
        setDifficulty(d.difficulty ?? "MEDIUM");
        setLang(d.lang ?? "bn");
        setStem(d.stem ?? "");
        setMarks(d.marks ?? "2");
        setFinalAnswer(d.finalAnswer ?? "");
        setSourceLabel(d.sourceLabel ?? "");
        setSourceYear(d.sourceYear ?? "");
        setMessage("Recovered an unsaved local draft.");
      } catch (err) {
        console.error("Failed to parse draft JSON", err);
      }
    }
  }, [draftKey, editing]);

  useEffect(() => {
    const t = setTimeout(() => {
      if (!editorReady) return;
      localStorage.setItem(
        draftKey,
        JSON.stringify({
          chapterId,
          type,
          difficulty,
          lang,
          stem,
          marks,
          finalAnswer,
          sourceLabel,
          sourceYear,
          solutionSummary,
          solutionFinalAnswer,
          savedAt: new Date().toISOString(),
        }),
      );
    }, 700);
    return () => clearTimeout(t);
  }, [chapterId, type, difficulty, lang, stem, marks, finalAnswer, sourceLabel, sourceYear, solutionSummary, solutionFinalAnswer, draftKey, editorReady]);

  useEffect(() => {
    if (!id) return;
    const questionId = id;
    let active = true;
    setEditorReady(false);

    async function loadEditor() {
      try {
        const states = await authoringApi.languageStates(questionId);
        if (!active) return;
        const selectedState = states.find((x) => x.languageCode === lang) ?? null;

        if (!requestedLanguage && !selectedState?.currentVersionId && !selectedState?.publishedVersionId) {
          const preferred = states.find((x) => x.publishedVersionId) ?? states.find((x) => x.currentVersionId);
          if (preferred && preferred.languageCode !== lang) {
            setLang(preferred.languageCode);
            return;
          }
        }

        let q: QuestionDetail;
        let referenceMarks: number | null | undefined;
        if (selectedState?.currentVersionId || selectedState?.publishedVersionId) {
          q = await authoringApi.detail(questionId, lang);
          if (!active) return;
          setReferenceVersion(null);
          setLanguageState(selectedState);
        } else {
          const base = await authoringApi.detail(questionId);
          if (!active) return;
          if (!requestedLanguage && base.version?.languageCode && base.version.languageCode !== lang) {
            setLang(base.version.languageCode);
            return;
          }
          setReferenceVersion(base.version ?? null);
          referenceMarks = base.version?.marks;
          q = { ...base, version: null, solution: null };
          setLanguageState(null);
        }

        setQuestion(q);
        setStem(q.version?.stem ?? "");
        setMarks(String(q.version?.marks ?? referenceMarks ?? ""));
        setFinalAnswer(q.version?.finalAnswer ?? "");
        setType(q.questionType ?? "CQ");
        catalogApi
          .questionSource(questionId)
          .then((meta) => {
            if (active) {
              setSourceLabel(meta.sourceLabel ?? "");
              setSourceYear(meta.sourceYear == null ? "" : String(meta.sourceYear));
            }
          })
          .catch(() => {});
        setDifficulty(q.difficulty ?? "MEDIUM");
        setSolution(q.solution ?? null);
        setSolutionSummary(q.solution?.version?.summary ?? "");
        setSolutionFinalAnswer(q.solution?.version?.finalAnswer ?? "");
        setSteps(Array.isArray(q.solution?.version?.steps) ? q.solution.version.steps : []);
        setMcqOptions(Array.isArray(q.version?.options) ? q.version.options : []);
        setMcqExplanation(
          q.version?.explanations?.find((x) => x.languageCode === lang)?.explanation
            ?? q.version?.explanations?.[0]?.explanation
            ?? "",
        );
        setEditorReady(true);

        const raw = localStorage.getItem(draftKey);
        if (raw) {
          try {
            const d = JSON.parse(raw);
            if ((d.lang ?? "bn") === lang) {
              setStem(d.stem ?? q.version?.stem ?? "");
              setMarks(d.marks ?? String(q.version?.marks ?? ""));
              setFinalAnswer(d.finalAnswer ?? q.version?.finalAnswer ?? "");
              setSolutionSummary(d.solutionSummary ?? q.solution?.version?.summary ?? "");
              setSolutionFinalAnswer(d.solutionFinalAnswer ?? q.solution?.version?.finalAnswer ?? "");
              setMessage("Recovered a local draft. Save draft when ready.");
            }
          } catch (err) {
            console.error("Failed to parse local draft", err);
          }
        }
      } catch (e) {
        if (active) setError(e instanceof Error ? e.message : String(e));
      }
    }

    void loadEditor();
    authoringApi
      .history(questionId)
      .then((data) => {
        if (active) {
          setHistory(
            data as {
              versions: Array<{ id: string; versionNo: number; languageCode: string; stem: string; marks?: number | null }>;
            },
          );
        }
      })
      .catch(() => {
        if (active) setHistory(null);
      });

    return () => {
      active = false;
    };
  }, [id, draftKey, lang, requestedLanguage]);

  async function create() {
    if (!chapterId || !stem.trim() || (!targetBlockId && !createBlockFirst)) {
      setError("Chapter, a destination block, and question statement are required. Create or select a block first.");
      return;
    }
    setSaving(true);
    setError("");
    try {
      let blockId = targetBlockId;
      if (createBlockFirst) {
        const created = await chapterContentApi.createBlock(chapterId, {
          blockType: newBlockType,
          title: newBlockTitle.trim() || "New block",
          numberLabel: null,
          displayOrder: chapterTree?.blocks.length ?? 0,
          metadata: {},
        });
        blockId = created.id;
      }
      const q = await authoringApi.createQuestion({
        chapterId,
        questionType: type,
        difficulty,
        languageCode: lang,
        stem,
        marks: Number(marks),
        sourceLabel: sourceLabel.trim() || null,
        sourceYear: sourceYear ? Number(sourceYear) : null,
        finalAnswer,
      });
      try {
        await chapterContentApi.createItem(blockId, {
          nodeType: "QUESTION",
          title: stem.trim().slice(0, 120),
          numberLabel: null,
          displayOrder: chapterTree?.blocks.find((b) => b.id === blockId)?.items.length ?? 0,
          questionId: q.id,
          metadata: {},
        });
      } catch (linkError) {
        setError(
          `Question ${q.id} was created, but could not be linked to the selected block. Open Chapter Content Builder and add this question manually. Details: ${
            linkError instanceof Error ? linkError.message : String(linkError)
          }`,
        );
        setQuestion(q);
        return;
      }
      setQuestion(q);
      localStorage.removeItem(draftKey);
      setMessage("Question draft created.");
      nav(`/questions/${q.id}`, { replace: true });
    } catch (e) {
      setError(e instanceof Error ? e.message : "Save failed");
    } finally {
      setSaving(false);
    }
  }

  async function saveVersion() {
    if (!question?.id) return;
    setSaving(true);
    setError("");
    try {
      const currentVersion = question.version;
      const publishedQuestionVersionId = languageState?.publishedVersionId ?? question.publishedVersionId;
      const editableExistingVersion = Boolean(
        currentVersion && currentVersion.languageCode === lang && currentVersion.id !== publishedQuestionVersionId,
      );

      const v = editableExistingVersion && currentVersion
        ? await authoringApi.updateVersion(question.id, currentVersion.id, {
            languageCode: lang,
            stem,
            marks: Number(marks),
            finalAnswer,
            expectedLockVersion: currentVersion.lockVersion ?? 0,
          })
        : await authoringApi.addQuestionVersion(question.id, {
            languageCode: lang,
            stem,
            marks: Number(marks),
            finalAnswer,
          });

      setQuestion({ ...question, version: { ...v } });
      await catalogApi.updateQuestionSource(question.id, sourceLabel, sourceYear ? Number(sourceYear) : null);
      if (question.status !== "PUBLISHED" && question.status !== "ARCHIVED") {
        await catalogApi.updateQuestionClassification(question.id, type, difficulty);
      }
      setLanguageState({
        ...languageState,
        languageCode: lang,
        currentVersionId: v.id,
        publishedVersionId: languageState?.publishedVersionId ?? null,
        status: "DRAFT",
      });
      localStorage.removeItem(draftKey);
      setMessage(
        editableExistingVersion
          ? "Language draft updated."
          : `New ${lang === "bn" ? "Bangla" : "English"} version added. Submit it for review when ready.`,
      );
    } catch (e) {
      setError(e instanceof Error ? e.message : "Save failed");
    } finally {
      setSaving(false);
    }
  }

  async function refreshLanguageState() {
    if (!question?.id) return;
    const states = await authoringApi.languageStates(question.id);
    setLanguageState(states.find((x) => x.languageCode === lang) ?? null);
  }

  async function languageAction(action: "submit" | "approve" | "publish") {
    if (!question?.id || !question.version) return;
    setSaving(true); setError("");
    try {
      if (action === "submit") await authoringApi.submitLanguage(question.id, question.version.id);
      else if (action === "approve") await authoringApi.reviewLanguage(question.id, question.version.id, "APPROVED");
      else await authoringApi.publishBundle(question.id, question.version.id,
        languageState?.solutionCurrentVersionId ?? (solution?.version?.languageCode === lang ? solution.version.id : null));
      await refreshLanguageState();
      setMessage(`${lang === "bn" ? "Bangla" : "English"} version ${action === "submit" ? "submitted for review" : action === "approve" ? "approved" : "published"}.`);
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally { setSaving(false); }
  }

  async function createOrUpdateSolution() {
    if (!question?.id) return;
    setSaving(true);
    setError("");
    try {
      if (solution?.version && solution.version.languageCode === lang
          && solution.version.id !== (languageState?.solutionPublishedVersionId ?? solution.publishedVersionId)) {
        const v = await authoringApi.updateSolution(
          question.id,
          solution.version.id,
          {
            languageCode: lang,
            summary: solutionSummary,
            finalAnswer: solutionFinalAnswer,
            expectedLockVersion: solution.version.lockVersion ?? 0,
            steps: steps.map((s, i) => ({
              stepNo: i + 1,
              title: s.title ?? "",
              body: s.body ?? "",
              sourceStepId: s.id || null,
            })),
          },
        );
        setSolution({ ...solution, version: v });
        setSteps(v.steps ?? []);
        setSolutionSummary(v.summary ?? "");
        setSolutionFinalAnswer(v.finalAnswer ?? "");
      } else {
        const v = await authoringApi.createSolution(question.id, {
          languageCode: lang,
          summary: solutionSummary,
          finalAnswer: solutionFinalAnswer,
          steps: steps.map((s, i) => ({
            stepNo: i + 1,
            title: s.title ?? "",
            body: s.body ?? "",
          })),
        });
        setSolution({ id: question.id, status: "DRAFT", version: v });
        setSteps(v.steps ?? []);
        setSolutionSummary(v.summary ?? "");
        setSolutionFinalAnswer(v.finalAnswer ?? "");
      }
      await refreshLanguageState();
      setMessage("Solution saved.");
    } catch (e) {
      setError(e instanceof Error ? e.message : "Solution save failed");
    } finally {
      setSaving(false);
    }
  }

  async function archiveQuestion() {
    if (!id || !window.confirm("Archive this question? It will disappear from student content but its versions, bookmarks and history will be preserved.")) return;
    setSaving(true); setError("");
    try {
      await catalogApi.archiveQuestion(id);
      nav("/content");
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally { setSaving(false); }
  }

  async function restoreQuestion() {
    if (!id) return;
    setSaving(true); setError("");
    try {
      await catalogApi.restoreQuestion(id);
      const q = await authoringApi.detail(id, lang);
      setQuestion(q);
      setStem(q.version?.stem ?? "");
      setSteps(q.solution?.version?.steps ?? []);
      setMessage("Question restored as a draft. Submit it for review before republishing.");
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally { setSaving(false); }
  }

  async function restoreVersion(versionId: string, versionLanguage: string) {
    if (!id || !window.confirm("Restore this historical version as a new draft? The old version will remain unchanged.")) return;
    setSaving(true); setError("");
    try {
      const restored = await authoringApi.rollback(id, versionId);
      setLang(versionLanguage);
      setQuestion(restored);
      setReferenceVersion(null);
      setLanguageState((await authoringApi.languageStates(id)).find(x => x.languageCode === versionLanguage) ?? null);
      setStem(restored.version?.stem ?? "");
      setMarks(String(restored.version?.marks ?? ""));
      setFinalAnswer(restored.version?.finalAnswer ?? "");
      setMcqOptions(restored.version?.options ?? []);
      setMcqExplanation(restored.version?.explanations?.find(x => x.languageCode === versionLanguage)?.explanation ?? "");
      setMessage("Historical version restored as a new draft.");
      setHistory(await authoringApi.history(id) as { versions: Array<{ id: string; versionNo: number; languageCode: string; stem: string; marks?: number | null }> });
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally { setSaving(false); }
  }

  const warning = useMemo(() => latexWarning(stem), [stem]);

  return (
    <div>
      <div className="page-head">
        <div>
          <span className="eyebrow">AUTHORING</span>
          <h1>{editing ? "Edit question" : "Create question"}</h1>
          <p>
            Draft safely, preview formulas, attach figures, then submit for
            review.
          </p>
        </div>
        <div className="actions">
          {editing && question?.status !== "ARCHIVED" && <button className="danger ghost" disabled={saving} onClick={() => void archiveQuestion()}>Archive question</button>}
          {editing && question?.status === "ARCHIVED" && <button className="primary" disabled={saving} onClick={() => void restoreQuestion()}>Restore as draft</button>}
          <button className="ghost" onClick={() => nav("/content")}>Back to library</button>
        </div>
      </div>
      {error && <div className="error-banner">{error}</div>}
      {message && <div className="success-banner">{message}</div>}
      {question?.status === "ARCHIVED" && <div className="warning">This question is archived and read-only. Restore it as a draft before editing its content.</div>}
      <div className="editor-grid">
        <section className="panel">
          <div className="panel-title">
            <div>
              <h2>Question</h2>
              <span>Structured academic metadata</span>
            </div>
            <span
              className={`badge ${question?.status?.toLowerCase() ?? "draft"}`}
            >
              {question?.status ?? "DRAFT"}
            </span>
          </div>
          {question?.version && (languageState?.publishedVersionId ?? question.publishedVersionId) === question.version.id && (
            <div className="notice">This is a published, immutable version. Saving edits creates a new draft; the published content remains unchanged.</div>
          )}
          {!editing && (
            <div className="filters three">
              <label>
                Subject
                <select
                  value={subjectId}
                  onChange={(e) => {
                    setSubjectId(e.target.value);
                    setPaperId("");
                    setChapterId("");
                    setPapers([]);
                    setChapters([]);
                  }}
                >
                  <option value="">Select</option>
                  {subjects?.map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.name}
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Paper
                <select
                  value={paperId}
                  onChange={(e) => {
                    setPaperId(e.target.value);
                    setChapterId("");
                    setChapters([]);
                  }}
                  disabled={!subjectId}
                >
                  <option value="">Select</option>
                  {papers?.map((p) => (
                    <option key={p.id} value={p.id}>
                      {p.name}
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Chapter
                <select
                  value={chapterId}
                  onChange={(e) => setChapterId(e.target.value)}
                  disabled={!paperId}
                >
                  <option value="">Select</option>
                  {chapters?.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.title}
                    </option>
                  ))}
                </select>
              </label>
            </div>
          )}
          {!editing && chapterId && (
            <section className="panel question-block-destination">
              <h3>Destination block <span className="required">*</span></h3>
              <p className="muted">Every new question is linked to a chapter content block so it appears in the student's chapter structure.</p>
              <label>Existing block
                <select value={createBlockFirst ? "__new__" : targetBlockId} onChange={e => {
                  if (e.target.value === "__new__") { setCreateBlockFirst(true); setTargetBlockId(""); }
                  else { setCreateBlockFirst(false); setTargetBlockId(e.target.value); }
                }}>
                  <option value="">Select a block</option>
                  {chapterTree?.blocks.map(b => <option key={b.id} value={b.id}>{b.numberLabel ? `${b.numberLabel} · ` : ""}{b.title || b.blockType} ({b.blockType})</option>)}
                  <option value="__new__">＋ Create a new block</option>
                </select>
              </label>
              {createBlockFirst && <div className="filters two">
                <label>New block type<select value={newBlockType} onChange={e => setNewBlockType(e.target.value)}>{["EXERCISE","QUESTION_GROUP","THEORY_MCQ","WORKED_EXAMPLE","STUDENTS_WORK","TOPIC_GROUP","INSTRUCTION","PASSAGE","CUSTOM"].map(x => <option key={x}>{x}</option>)}</select></label>
                <label>Block title<input value={newBlockTitle} onChange={e => setNewBlockTitle(e.target.value)} placeholder="e.g. অনুশীলনী ১" /></label>
              </div>}
              {!chapterTree && <small className="muted">Loading blocks…</small>}
              {chapterTree?.blocks.length === 0 && !createBlockFirst && <p className="warning">No blocks exist in this chapter. Choose “Create a new block” to continue.</p>}
            </section>
          )}
          {referenceVersion && !question?.version && (
            <div className="translation-reference">
              <div className="panel-title"><div><h3>Translation reference · {referenceVersion.languageCode?.toUpperCase()}</h3><span>Existing source version; it will not be modified.</span></div></div>
              <div className="preview-box"><MathText text={referenceVersion.stem ?? ""} /></div>
              <button className="ghost" type="button" onClick={() => setStem(referenceVersion.stem ?? "")}>Copy reference text into {lang === "bn" ? "Bangla" : "English"} editor</button>
            </div>
          )}
          <div className="filters three">
            <label>
              Language
              <select value={lang} onChange={(e) => setLang(e.target.value)}>
                <option value="bn">Bangla</option>
                <option value="en">English</option>
              </select>
              <small className="muted">Switch language to load its version. If none exists, Save draft creates it without replacing the other language.</small>
            </label>
            <label>
              Type
              <select value={type} disabled={editing && (question?.status === "PUBLISHED" || question?.status === "ARCHIVED")} onChange={(e) => setType(e.target.value)}>
                <option>MCQ</option>
                <option>CQ</option>
                <option>NUMERICAL</option>
                <option>SHORT</option>
                <option>OTHER</option>
              </select>
            </label>
            <label>
              Difficulty
              <select
                value={difficulty}
                disabled={editing && (question?.status === "PUBLISHED" || question?.status === "ARCHIVED")}
                onChange={(e) => setDifficulty(e.target.value)}
              >
                <option>EASY</option>
                <option>MEDIUM</option>
                <option>HARD</option>
              </select>
            </label>
          </div>
          {editing && question?.status === "PUBLISHED" && (
            <p className="muted">Question type and difficulty are locked while a published question exists, so practice filters do not change before an approved content transition.</p>
          )}
          <div className="filters two">
            <label>
              Marks
              <input
                type="number"
                min="0"
                value={marks}
                onChange={(e) => setMarks(e.target.value)}
              />
            </label>
            <label>
              Final answer
              <input
                value={finalAnswer}
                onChange={(e) => setFinalAnswer(e.target.value)}
                placeholder="Optional short final answer"
              />
            </label>
          </div>
          <div className="filters two">
            <label>Source / Board / Institution<input value={sourceLabel} onChange={e=>setSourceLabel(e.target.value)} placeholder="B.B / BUET / ঢাকা বোর্ড" maxLength={120}/></label>
            <label>Year<input type="number" min="1950" max="2150" value={sourceYear} onChange={e=>setSourceYear(e.target.value)} placeholder="2023"/></label>
          </div>
          <label>
            Question statement
            <textarea
              className="large"
              value={stem}
              onChange={(e) => setStem(e.target.value)}
              placeholder="Use LaTeX such as $v=u+at$ or \(x^2\)."
            />
          </label>
          {warning && <div className="warning">{warning}</div>}
          <div className="preview">
            <strong>Student preview</strong>
            <div className="preview-box">
              {stem ? <MathText text={stem} /> : "Your question will appear here."}
            </div>
          </div>
          <div className="actions">
            {editing ? (
              <button
                className="primary"
                disabled={saving || question?.status === "ARCHIVED"}
                onClick={() => void saveVersion()}
              >
                {saving ? "Saving…" : ((languageState?.publishedVersionId ?? question?.publishedVersionId) === question?.version?.id ? "Create editable draft" : "Save draft")}
              </button>
            ) : (
              <button
                className="primary"
                disabled={saving}
                onClick={() => void create()}
              >
                {saving ? "Creating…" : "Create draft"}
              </button>
            )}
          </div>
          {question?.version && type === "MCQ" && (
            <div className="mcq-box">
              <div className="panel-title">
                <div>
                  <h3>MCQ options & explanation</h3>
                  <span>Keep option order stable.</span>
                </div>
              </div>
              {mcqOptions.map((o, i) => (
                <div className="filters three" key={i}>
                  <input
                    placeholder="A"
                    value={o.optionKey ?? ""}
                    onChange={(e) =>
                      setMcqOptions(
                        mcqOptions.map((x, j) =>
                          j === i ? { ...x, optionKey: e.target.value } : x,
                        ),
                      )
                    }
                  />
                  <input
                    placeholder="Option text"
                    value={o.optionText ?? ""}
                    onChange={(e) =>
                      setMcqOptions(
                        mcqOptions.map((x, j) =>
                          j === i ? { ...x, optionText: e.target.value } : x,
                        ),
                      )
                    }
                  />
                  <label className="check">
                    <input
                      type="checkbox"
                      checked={Boolean(o.correct)}
                      onChange={(e) =>
                        setMcqOptions(
                          mcqOptions.map((x, j) =>
                            j === i ? { ...x, correct: e.target.checked } : x,
                          ),
                        )
                      }
                    />{" "}
                    Correct
                  </label>
                  <button type="button" className="ghost" onClick={() => setMcqOptions(mcqOptions.filter((_, j) => j !== i))}>Remove</button>
                </div>
              ))}
              <button
                className="ghost"
                onClick={() =>
                  setMcqOptions([
                    ...mcqOptions,
                    {
                      id: "",
                      optionKey: String.fromCharCode(65 + mcqOptions.length),
                      optionText: "",
                      correct: false,
                      displayOrder: mcqOptions.length,
                    },
                  ])
                }
              >
                + Add option
              </button>
              <label>
                Explanation
                <textarea
                  value={mcqExplanation}
                  onChange={(e) => setMcqExplanation(e.target.value)}
                  placeholder="Explain why the correct answer is correct."
                />
              </label>
              {(languageState?.publishedVersionId ?? question.publishedVersionId) === question.version.id && (
                <div className="warning">Published MCQ options are read-only. Create an editable draft above before saving option changes.</div>
              )}
              <div className="actions">
                <button
                  className="ghost"
                  disabled={saving || (languageState?.publishedVersionId ?? question.publishedVersionId) === question.version.id}
                  onClick={async () => {
                    try {
                      if (!question.version) return;
                      await authoringApi.mcqOptions(
                        question.id,
                        question.version.id,
                        mcqOptions.map((x, i) => ({
                          optionKey: x.optionKey,
                          optionText: x.optionText,
                          correct: Boolean(x.correct),
                          displayOrder: i,
                        })),
                      );
                      await authoringApi.mcqExplanation(
                        question.id,
                        question.version.id,
                        { languageCode: lang, explanation: mcqExplanation },
                      );
                      setMessage("MCQ saved.");
                    } catch (e) {
                      setError(e instanceof Error ? e.message : String(e));
                    }
                  }}
                >
                  Save MCQ
                </button>
              </div>
            </div>
          )}
        </section>
        {question?.version && (
          <section className="panel">
            <div className="panel-title">
              <div>
                <h2>Figures & graphs</h2>
                <span>Attach to this exact question version</span>
              </div>
            </div>
            <MediaUploader
              targetType="questionVersion"
              targetId={question.version.id}
              existing={question.version.media ?? []}
            />
          </section>
        )}
      </div>
      {question?.id && (
        <section className="panel solution-panel">
          <div className="panel-title">
            <div>
              <h2>Solution</h2>
              <span>Ordered steps with exact-step media</span>
            </div>
          </div>
          <div className="filters two">
            <label>Solution summary
              <textarea value={solutionSummary} onChange={(e) => setSolutionSummary(e.target.value)} placeholder="Optional solution overview" />
            </label>
            <label>Final answer
              <textarea value={solutionFinalAnswer} onChange={(e) => setSolutionFinalAnswer(e.target.value)} placeholder="Final result / answer" />
            </label>
          </div>
          <div className="panel-title">
            <div><span>Solution language workflow</span><small className="muted">Status: {languageState?.solutionStatus ?? solution?.status ?? "NO SOLUTION"}</small></div>
            <div className="actions">
              {solution?.version && solution.version.languageCode === lang && (languageState?.solutionStatus === "DRAFT" || languageState?.solutionStatus === "CHANGES_REQUESTED") && (
                <button className="ghost" disabled={saving} onClick={async () => { try { await authoringApi.submitSolutionLanguage(question.id, solution.version!.id); await refreshLanguageState(); setMessage("Solution submitted for review."); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }}>Submit solution</button>
              )}
              {solution?.version && solution.version.languageCode === lang && languageState?.solutionStatus === "SUBMITTED" && (
                <button className="ghost" disabled={saving} onClick={async () => { try { await authoringApi.reviewSolutionLanguage(question.id, solution.version!.id, "APPROVED"); await refreshLanguageState(); setMessage("Solution approved."); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }}>Approve solution</button>
              )}
              {solution?.version && solution.version.languageCode === lang && languageState?.solutionStatus === "APPROVED" && (
                <button className="primary" disabled={saving} onClick={async () => { try { await authoringApi.publishSolutionLanguage(question.id, solution.version!.id); await refreshLanguageState(); setMessage("Solution published."); } catch (e) { setError(e instanceof Error ? e.message : String(e)); } }}>Publish solution</button>
              )}
            </div>
          </div>
          {solution?.version && (languageState?.solutionPublishedVersionId ?? solution.publishedVersionId) === solution.version.id && (
            <div className="notice">The published solution is immutable. Saving creates a new draft with the existing steps and figures copied.</div>
          )}
          {steps.map((s, i) => (
            <div className="step-card" key={s.id ?? i}>
              <div className="step-head">
                <strong>Step {i + 1}</strong>
                <div className="actions">
                  <button type="button" className="ghost" disabled={i === 0} onClick={() => {
                    const next = [...steps]; [next[i - 1], next[i]] = [next[i], next[i - 1]]; setSteps(next);
                  }}>↑</button>
                  <button type="button" className="ghost" disabled={i === steps.length - 1} onClick={() => {
                    const next = [...steps]; [next[i + 1], next[i]] = [next[i], next[i + 1]]; setSteps(next);
                  }}>↓</button>
                  <button type="button" className="ghost" onClick={() => setSteps(steps.filter((_, j) => j !== i))}>Remove</button>
                </div>
              </div>
              <input
                placeholder="Step title"
                value={s.title ?? ""}
                onChange={(e) =>
                  setSteps(
                    steps.map((x, j) =>
                      j === i ? { ...x, title: e.target.value } : x,
                    ),
                  )
                }
              />
              <textarea
                value={s.body ?? ""}
                onChange={(e) =>
                  setSteps(
                    steps.map((x, j) =>
                      j === i ? { ...x, body: e.target.value } : x,
                    ),
                  )
                }
                placeholder="Explain the calculation or reasoning. LaTeX is supported."
              />
              {s.id && (
                <MediaUploader
                  targetType="solutionStep"
                  targetId={s.id}
                  existing={s.media ?? []}
                />
              )}
            </div>
          ))}
          <div className="actions">
            <button
              className="ghost"
              onClick={() =>
                setSteps([
                  ...steps,
                  { id: "", stepNo: steps.length + 1, title: "", body: "", media: [] },
                ])
              }
            >
              + Add solution step
            </button>
            <button
              className="primary"
              disabled={saving || question?.status === "ARCHIVED"}
              onClick={() => void createOrUpdateSolution()}
            >
              Save solution
            </button>
          </div>
        </section>
      )}
      {question?.version && (
        <section className="panel">
          <div className="panel-title">
            <div>
              <h2>Tags</h2>
              <span>Create and attach a reusable tag to this version.</span>
            </div>
          </div>
          <div className="filters two">
            <label>
              Code
              <input
                value={tagCode}
                onChange={(e) => setTagCode(e.target.value)}
                placeholder="mechanics"
              />
            </label>
            <label>
              Label
              <input
                value={tagLabel}
                onChange={(e) => setTagLabel(e.target.value)}
                placeholder="Mechanics"
              />
            </label>
          </div>
          <div className="actions">
            <button
              className="ghost"
              disabled={!tagCode || !tagLabel}
              onClick={async () => {
                try {
                  if (!question.version) return;
                  const t = await catalogApi.createTag({
                    code: tagCode,
                    label: tagLabel,
                  });
                  await catalogApi.attachTag(
                    t.id,
                    question.id,
                    question.version.id,
                  );
                  setTagCode("");
                  setTagLabel("");
                  setMessage("Tag attached.");
                } catch (e) {
                  setError(e instanceof Error ? e.message : String(e));
                }
              }}
            >
              Create & attach tag
            </button>
          </div>
        </section>
      )}
      {question?.id && question.version && (
        <section className="panel">
          <div className="panel-title">
            <div>
              <h2>{lang === "bn" ? "বাংলা" : "English"} version workflow</h2>
              <span>Each language is reviewed and published independently. Existing published translations remain available while a new draft is prepared.</span>
            </div>
            <span className="badge">{languageState?.status ?? "DRAFT"}</span>
          </div>
          <div className="actions">
            {languageState && (languageState.status === "DRAFT" || languageState.status === "CHANGES_REQUESTED") && (
              <button className="primary" disabled={saving || !question.version} onClick={() => void languageAction("submit")}>Submit this language for review</button>
            )}
            {languageState?.status === "SUBMITTED" && (
              <button className="ghost" disabled={saving} onClick={() => void languageAction("approve")}>Approve this language</button>
            )}
            {languageState?.status === "APPROVED" && (
              <button className="primary" disabled={saving} onClick={() => void languageAction("publish")}>Publish this language</button>
            )}
            {languageState?.status === "PUBLISHED" && languageState.currentVersionId === languageState.publishedVersionId && (
              <span className="muted">This language version is published.</span>
            )}
          </div>
        </section>
      )}
      {question?.id && (
        <section className="panel">
          <div className="panel-title">
            <div>
              <h2>Workflow</h2>
              <span>Role-aware editorial transitions</span>
            </div>
          </div>
          <div className="actions">
            {question.status === "DRAFT" ||
            question.status === "CHANGES_REQUESTED" ? (
              <button
                className="primary"
                onClick={async () => {
                  try {
                    const q = await authoringApi.submit(question.id);
                    setQuestion(q);
                    setMessage("Submitted for review.");
                  } catch (e) {
                    setError(String(e));
                  }
                }}
              >
                Submit for review
              </button>
            ) : null}
            {question.status === "SUBMITTED" && (
              <span className="muted">Waiting for reviewer action.</span>
            )}
          </div>
        </section>
      )}
      {question?.id && (
        <section className="panel question-history-panel">
          <div className="panel-title"><div><h2>Version history</h2><span>Restore creates a new draft; historical versions are never overwritten.</span></div></div>
          {!history?.versions?.length ? <p className="muted">No version history is available.</p> : history.versions.map((v) => (
            <div className="history-version-row" key={v.id}>
              <div>
                <strong>v{v.versionNo} · {v.languageCode.toUpperCase()}</strong>
                <span className="muted">{v.marks ?? "—"} marks · {v.id.slice(0, 8)}</span>
                <div className="history-stem"><MathText text={v.stem} /></div>
              </div>
              <button className="ghost" disabled={saving || v.id === question.version?.id} onClick={() => void restoreVersion(v.id, v.languageCode)}>Restore as draft</button>
            </div>
          ))}
        </section>
      )}
    </div>
  );
}