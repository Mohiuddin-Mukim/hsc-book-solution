import { apiFetch } from "./http";
import type {
  QuestionDetail,
  QuestionVersionDetail,
  SolutionVersionDetail,
} from "./authoringContracts";


async function req(path: string, init: RequestInit = {}) {
  return apiFetch(path, init, true);
}
export const authoringApi = {
  detail: (qid: string, language?: string) =>
    req(`/admin/authoring/questions/${qid}${language ? `?language=${encodeURIComponent(language)}` : ""}`).then(
      (r) => r.json() as Promise<QuestionDetail>,
    ),
  languageStates: (qid: string) =>
    req(`/admin/authoring/questions/${qid}/languages`).then((r) => r.json() as Promise<Array<{
      languageCode: string; currentVersionId?: string | null; publishedVersionId?: string | null; status: string;
      currentVersionNo?: number | null; publishedVersionNo?: number | null;
      solutionCurrentVersionId?: string | null; solutionPublishedVersionId?: string | null; solutionStatus?: string | null;
    }>>),
  unpublishedContent: (chapterId?: string) =>
    req(`/admin/authoring/unpublished-content${chapterId ? `?chapterId=${encodeURIComponent(chapterId)}` : ""}`).then((r) => r.json() as Promise<Array<{
      questionId: string; chapterId?: string; questionType: string; questionStatus: string; chapterCode: string;
      languageCode: string; questionVersionId?: string | null; questionPublishedVersionId?: string | null;
      questionLanguageStatus: string; questionVersionNo?: number | null; stem?: string | null;
      solutionId?: string | null; solutionVersionId?: string | null; solutionPublishedVersionId?: string | null;
      solutionLanguageStatus?: string | null; solutionVersionNo?: number | null;
    }>>),
  publishBundle: (qid: string, questionVersionId: string, solutionVersionId?: string | null) =>
    req(`/admin/authoring/questions/${qid}/publish-bundle`, {
      method: "POST", body: JSON.stringify({ questionVersionId, solutionVersionId: solutionVersionId ?? null }),
    }).then((r) => r.json()),
  submitSolutionLanguage: (qid: string, vid: string, note?: string) =>
    req(`/admin/authoring/questions/${qid}/solution/versions/${vid}/submit`, {
      method: "POST", body: JSON.stringify({ note }),
    }).then((r) => r.json()),
  reviewSolutionLanguage: (qid: string, vid: string, status: "APPROVED" | "CHANGES_REQUESTED", note?: string) =>
    req(`/admin/authoring/questions/${qid}/solution/versions/${vid}/review`, {
      method: "POST", body: JSON.stringify({ targetStatus: status, note }),
    }).then((r) => r.json()),
  publishSolutionLanguage: (qid: string, vid: string, note?: string) =>
    req(`/admin/authoring/questions/${qid}/solution/versions/${vid}/publish`, {
      method: "POST", body: JSON.stringify({ note }),
    }).then((r) => r.json()),
  languageQueue: (status = "SUBMITTED") =>
    req(`/admin/authoring/language-review-queue?status=${encodeURIComponent(status)}`).then((r) => r.json() as Promise<Array<{
      questionId: string; questionType: string; chapterCode: string; languageCode: string;
      versionId: string; status: string; versionNo: number; stem: string; marks?: number | null;
    }>>),
  submitLanguage: (qid: string, vid: string, note?: string) =>
    req(`/admin/authoring/questions/${qid}/versions/${vid}/submit`, {
      method: "POST", body: JSON.stringify({ note }),
    }).then((r) => r.json()),
  reviewLanguage: (qid: string, vid: string, status: "APPROVED" | "CHANGES_REQUESTED", note?: string) =>
    req(`/admin/authoring/questions/${qid}/versions/${vid}/review`, {
      method: "POST", body: JSON.stringify({ targetStatus: status, note }),
    }).then((r) => r.json()),
  publishLanguage: (qid: string, vid: string, note?: string) =>
    req(`/admin/authoring/questions/${qid}/versions/${vid}/publish`, {
      method: "POST", body: JSON.stringify({ note }),
    }).then((r) => r.json()),
  createQuestion: (body: unknown) =>
    req("/admin/catalog/questions", {
      method: "POST",
      body: JSON.stringify(body),
    }).then((r) => r.json() as Promise<QuestionDetail>),
  mcqOptions: (qid: string, vid: string, body: unknown) =>
    req(`/admin/catalog/questions/${qid}/versions/${vid}/mcq-options`, {
      method: "POST",
      body: JSON.stringify(body),
    }).then((r) => r.json()),
  mcqExplanation: (qid: string, vid: string, body: unknown) =>
    req(`/admin/catalog/questions/${qid}/versions/${vid}/mcq-explanation`, {
      method: "POST",
      body: JSON.stringify(body),
    }).then((r) => r.json()),
  updateVersion: (qid: string, vid: string, body: unknown) =>
    req(`/admin/authoring/questions/${qid}/versions/${vid}`, {
      method: "PUT",
      body: JSON.stringify(body),
    }).then((r) => r.json() as Promise<QuestionVersionDetail>),
  addQuestionVersion: (qid: string, body: { languageCode: string; stem: string; marks: number; finalAnswer?: string }) =>
    req(`/admin/catalog/questions/${qid}/versions`, {
      method: "POST",
      body: JSON.stringify(body),
    }).then((r) => r.json() as Promise<QuestionVersionDetail>),
  createSolution: (qid: string, body: unknown) =>
    req(`/admin/catalog/questions/${qid}/solution/versions`, {
      method: "POST",
      body: JSON.stringify(body),
    }).then((r) => r.json() as Promise<SolutionVersionDetail>),
  updateSolution: (qid: string, vid: string, body: unknown) =>
    req(`/admin/authoring/questions/${qid}/solution/versions/${vid}`, {
      method: "PUT",
      body: JSON.stringify(body),
    }).then((r) => r.json() as Promise<SolutionVersionDetail>),
  submit: (qid: string, note?: string) =>
    req(`/admin/authoring/questions/${qid}/submit`, {
      method: "POST",
      body: JSON.stringify({ note }),
    }).then((r) => r.json() as Promise<QuestionDetail>),
  review: (qid: string, status: string, note?: string) =>
    req(`/admin/authoring/questions/${qid}/review`, {
      method: "POST",
      body: JSON.stringify({ targetStatus: status, note }),
    }).then((r) => r.json() as Promise<QuestionDetail>),
  publish: (qid: string, note?: string) =>
    req(`/admin/authoring/questions/${qid}/publish`, {
      method: "POST",
      body: JSON.stringify({ note }),
    }).then((r) => r.json() as Promise<QuestionDetail>),
  unpublish: (qid: string, note?: string) =>
    req(`/admin/authoring/questions/${qid}/unpublish`, {
      method: "POST",
      body: JSON.stringify({ note }),
    }).then((r) => r.json() as Promise<QuestionDetail>),
  rollback: (qid: string, versionId: string) =>
    req(`/admin/authoring/questions/${qid}/rollback`, {
      method: "POST",
      body: JSON.stringify({ targetVersionId: versionId }),
    }).then((r) => r.json() as Promise<QuestionDetail>),
  history: (qid: string) =>
    req(`/admin/authoring/questions/${qid}/history`).then((r) => r.json()),
  diff: (qid: string, a: string, b: string) =>
    req(
      `/admin/authoring/questions/${qid}/diff?fromVersionId=${a}&toVersionId=${b}`,
    ).then((r) => r.json()),
  comment: (qid: string, body: string, versionId?: string) =>
    req(`/admin/authoring/questions/${qid}/comments`, {
      method: "POST",
      body: JSON.stringify({ body, versionId }),
    }).then((r) => r.json()),
  queue: (status = "SUBMITTED") =>
    req(`/admin/authoring/review-queue?status=${status}`).then((r) => r.json()),
};
