import { authStore } from "../auth/authStore";
import type { PageResponse, SubjectSummary } from "./contracts";
const API = import.meta.env.VITE_API_BASE_URL ?? "http://localhost:8080/api/v1";
async function req(path: string, init: RequestInit = {}) {
  const h = new Headers(init.headers);
  h.set("Content-Type", "application/json");
  h.set("X-Client-Type", "ADMIN_WEB");
  const t = authStore.getToken();
  if (t) h.set("Authorization", `Bearer ${t}`);
  const r = await fetch(`${API}${path}`, {
    ...init,
    headers: h,
    credentials: "include",
  });
  if (!r.ok)
    throw new Error(
      (await r.json().catch(() => ({ message: "Request failed" }))).message ??
        "Request failed",
    );
  return r;
}
export const catalogApi = {
  subjects: (page = 0, size = 20) =>
    req(`/admin/catalog/subjects?page=${page}&size=${size}`).then(
      (r) => r.json() as Promise<PageResponse<SubjectSummary>>,
    ),
  createSubject: (x: {
    code: string;
    name: string;
    displayOrder: number;
    active: boolean;
  }) =>
    req("/admin/catalog/subjects", {
      method: "POST",
      body: JSON.stringify(x),
    }).then((r) => r.json() as Promise<SubjectSummary>),
  books: (subjectId: string) =>
    req(`/admin/catalog/books?subjectId=${subjectId}&page=0&size=100`).then((r) => r.json()),
  createBook: (x: {subjectId:string;paperId?:string|null;title:string;publisher?:string;isbn?:string}) =>
    req("/admin/catalog/books", {method:"POST", body:JSON.stringify(x)}).then(r=>r.json()),
  createEdition: (id:string,x:{editionLabel:string;publicationYear:number|null}) => req(`/admin/catalog/books/${id}/editions`,{method:"POST",body:JSON.stringify(x)}).then(r=>r.json()),
  updateBook: (id:string,x:{subjectId:string;paperId?:string|null;title:string;publisher?:string;isbn?:string}) =>
    req(`/admin/catalog/manage/books/${id}`, {method:"PUT", body:JSON.stringify(x)}).then(r=>r.json()),
  archiveBook: (id:string) => req(`/admin/catalog/manage/books/${id}`, {method:"DELETE"}),
  uploadBookCover: async (id:string,file:File) => {
    const h=new Headers(); h.set("X-Client-Type","ADMIN_WEB"); const t=authStore.getToken(); if(t)h.set("Authorization",`Bearer ${t}`);
    const data=new FormData(); data.append("file",file);
    const r=await fetch(`${API}/admin/catalog/manage/books/${id}/cover`,{method:"POST",headers:h,body:data,credentials:"include"});
    if(!r.ok)throw new Error((await r.json().catch(()=>({message:"Cover upload failed"}))).message??"Cover upload failed"); return r.json();
  },
  createPaper: (x:{subjectId:string;code:string;name:string;paperNumber:number|null;displayOrder:number}) => req("/admin/catalog/papers",{method:"POST",body:JSON.stringify(x)}).then(r=>r.json()),
  uploadPaperCover: async (id:string,file:File) => {const h=new Headers({"X-Client-Type":"ADMIN_WEB"});const t=authStore.getToken();if(t)h.set("Authorization",`Bearer ${t}`);const f=new FormData();f.append("file",file);const r=await fetch(`${API}/admin/catalog/manage/papers/${id}/cover`,{method:"POST",headers:h,body:f,credentials:"include"});if(!r.ok)throw new Error((await r.json().catch(()=>({message:"Cover upload failed"}))).message??"Cover upload failed");return r.json();},
  uploadChapterCover: async (id:string,file:File) => {const h=new Headers({"X-Client-Type":"ADMIN_WEB"});const t=authStore.getToken();if(t)h.set("Authorization",`Bearer ${t}`);const f=new FormData();f.append("file",file);const r=await fetch(`${API}/admin/catalog/manage/chapters/${id}/cover`,{method:"POST",headers:h,body:f,credentials:"include"});if(!r.ok)throw new Error((await r.json().catch(()=>({message:"Cover upload failed"}))).message??"Cover upload failed");return r.json();},
  createChapter: (x:{paperId:string;code:string;title:string;displayOrder:number}) => req("/admin/catalog/chapters",{method:"POST",body:JSON.stringify(x)}).then(r=>r.json()),
  updateChapter: (id:string,x:{paperId:string;code:string;title:string;displayOrder:number}) => req(`/admin/catalog/manage/chapters/${id}`,{method:"PUT",body:JSON.stringify(x)}).then(r=>r.json()),
  archiveChapter: (id:string) => req(`/admin/catalog/manage/chapters/${id}`,{method:"DELETE"}),
  archiveQuestion: (id:string) => req(`/admin/catalog/manage/questions/${id}`,{method:"DELETE"}),
  restoreQuestion: (id:string) => req(`/admin/catalog/manage/questions/${id}/restore`,{method:"POST"}),
  questionSource: (id:string) => req(`/admin/catalog/manage/questions/${id}/source`).then(r=>r.json() as Promise<{sourceLabel:string|null;sourceYear:number|null}>),
  updateQuestionClassification: (id:string, questionType:string, difficulty:string) =>
    req(`/admin/catalog/manage/questions/${id}/classification`, {method:"PUT", body:JSON.stringify({questionType,difficulty})}).then(r=>r.json()),
  updateQuestionSource: (id:string, sourceLabel:string, sourceYear:number|null) => req(`/admin/catalog/manage/questions/${id}/source`,{method:"PUT",body:JSON.stringify({sourceLabel:sourceLabel.trim()||null,sourceYear})}).then(r=>r.json()),
  papers: (subjectId: string) =>
    req(`/admin/catalog/papers?subjectId=${subjectId}&page=0&size=100`).then(
      (r) => r.json(),
    ),
  chapters: (paperId: string) =>
    req(`/admin/catalog/chapters?paperId=${paperId}&page=0&size=100`).then(
      (r) => r.json(),
    ),
  questions: (chapterId: string, page = 0, size = 100) =>
    req(
      `/admin/catalog/questions?chapterId=${chapterId}&publishedOnly=false&page=${page}&size=${size}`,
    ).then((r) => r.json()),
  tags: (page = 0, size = 100) =>
    req(`/admin/catalog/tags?page=${page}&size=${size}`).then((r) => r.json()),
  createTag: (x: { code: string; label: string }) =>
    req("/admin/catalog/tags", {
      method: "POST",
      body: JSON.stringify(x),
    }).then((r) => r.json()),
  attachTag: (tagId: string, qid: string, vid: string) =>
    req(`/admin/catalog/tags/${tagId}/questions/${qid}/versions/${vid}`, {
      method: "POST",
    }),
};
