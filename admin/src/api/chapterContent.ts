import { rawJson } from "./http";
import { authStore } from "../auth/authStore";
export interface ContentItem {
  id: string; parentItemId?: string | null; nodeType: string; externalId?: string | null;
  title?: string | null; numberLabel?: string | null; displayOrder: number;
  questionId?: string | null; metadata?: unknown; children: ContentItem[];
}
export interface ContentBlock {
  id: string; chapterId: string; externalId?: string | null; blockType: string;
  title?: string | null; numberLabel?: string | null; displayOrder: number;
  status: string; metadata?: unknown; items: ContentItem[];
}
export interface ChapterTree {
  chapter: { id: string; code: string; title: string; titleEn?: string | null; titleBn?: string | null; paperName?: string; bookTitle?: string; bookTitleEn?: string | null; bookTitleBn?: string | null; subjectName?: string };
  blocks: ContentBlock[];
}
export interface PackageValidation {
  valid: boolean; schemaVersion: string; blockCount: number; itemCount: number;
  errors: Array<{path:string;code:string;message:string}>;
  warnings: Array<{path:string;code:string;message:string}>;
}
export const chapterContentApi = {
  tree: (chapterId:string) => rawJson<ChapterTree>(`/admin/chapters/${chapterId}/content`),
  createBlock: (chapterId:string, body:unknown) => rawJson<{id:string}>(`/admin/chapters/${chapterId}/blocks`, {method:"POST",body:JSON.stringify(body)}),
  createItem: (blockId:string, body:unknown) => rawJson<{id:string}>(`/admin/chapters/blocks/${blockId}/items`, {method:"POST",body:JSON.stringify(body)}),
  updateBlock: (blockId:string, body:unknown) => rawJson<{updated:boolean}>(`/admin/chapters/blocks/${blockId}`, {method:"PUT",body:JSON.stringify(body)}),
  reorder: (chapterId:string, blockIds:string[]) => rawJson<{updated:number}>(`/admin/chapters/${chapterId}/blocks/order`, {method:"PUT",body:JSON.stringify({blockIds})}),
  submitBlock: (blockId:string) => rawJson<{status:string}>(`/admin/chapters/blocks/${blockId}/submit`, {method:"POST",body:"{}"}),
  reviewBlock: (blockId:string,targetStatus:string) => rawJson<{status:string}>(`/admin/chapters/blocks/${blockId}/review`, {method:"POST",body:JSON.stringify({targetStatus})}),
  publishBlock: (blockId:string) => rawJson<{status:string}>(`/admin/chapters/blocks/${blockId}/publish`, {method:"POST",body:"{}"}),
  validate: (chapterId:string, pkg:unknown) => rawJson<PackageValidation>(`/admin/chapters/${chapterId}/packages/validate`, {method:"POST",body:JSON.stringify(pkg)}),
  importPackage: (chapterId:string, pkg:unknown, mode:string, submitForReview:boolean, idempotencyKey:string) => rawJson<Record<string,unknown>>(`/admin/chapters/${chapterId}/packages/import`, {method:"POST",body:JSON.stringify({packageJson:pkg,mode,submitForReview,idempotencyKey})}),
  validateZip: async (chapterId:string,file:File) => {
    const api=import.meta.env.VITE_API_BASE_URL??"/api/v1";const form=new FormData();form.append("file",file);
    const headers=new Headers({"X-Client-Type":"ADMIN_WEB"});const token=authStore.getToken();if(token)headers.set("Authorization",`Bearer ${token}`);
    const response=await fetch(`${api}/admin/chapters/${chapterId}/packages/zip/validate`,{method:"POST",headers,body:form,credentials:"include"});
    if(!response.ok){const body=await response.json().catch(()=>({message:"ZIP validation failed"}));throw new Error(body.message??"ZIP validation failed");}return response.json() as Promise<PackageValidation & {zipEntryCount:number;mediaCount:number}>;
  },
  importZip: async (chapterId:string,file:File,mode:string,submitForReview:boolean,idempotencyKey:string) => {
    const api=import.meta.env.VITE_API_BASE_URL??"/api/v1";const form=new FormData();form.append("file",file);
    const headers=new Headers({"X-Client-Type":"ADMIN_WEB"});const token=authStore.getToken();if(token)headers.set("Authorization",`Bearer ${token}`);
    const response=await fetch(`${api}/admin/chapters/${chapterId}/packages/zip?mode=${encodeURIComponent(mode)}&submitForReview=${submitForReview}&idempotencyKey=${encodeURIComponent(idempotencyKey)}`,{method:"POST",headers,body:form,credentials:"include"});
    if(!response.ok){const body=await response.json().catch(()=>({message:"ZIP import failed"}));throw new Error(body.message??"ZIP import failed");}return response.json() as Promise<Record<string,unknown>>;
  },
  archive: (blockId:string) => rawJson<{archived:boolean}>(`/admin/chapters/blocks/${blockId}/archive`, {method:"POST",body:"{}"}),
};
