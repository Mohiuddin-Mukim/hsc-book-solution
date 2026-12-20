import { apiFetch } from "./http";

export type TransferFilters = {
  subjects: Array<{ id: string; code: string; name: string }>;
  papers: Array<{ id: string; code: string; name: string; paperNumber: number | null }>;
  authors: string[];
};
export type TransferResult = {
  dryRun?: boolean;
  valid: boolean;
  created?: Record<string, number>;
  updated?: Record<string, number>;
  skipped?: Record<string, number>;
  rowCounts?: Record<string, number>;
  totalRows?: number;
  totalCreated?: number;
  totalUpdated?: number;
  totalSkipped?: number;
  mediaAssetsNotImported?: number;
  mediaAssetsMissing?: number;
  mediaAttachmentsSkipped?: number;
  warnings?: string[];
  message?: string;
};

export const catalogTransferApi = {
  filters(subjectId?: string) {
    const q = subjectId ? `?subjectId=${encodeURIComponent(subjectId)}` : "";
    return apiFetch(`/admin/catalog-transfer/filters${q}`).then(r => r.json() as Promise<TransferFilters>);
  },
  async exportJson(subjectId: string, paperId?: string, author?: string) {
    const q = new URLSearchParams({ subjectId });
    if (paperId) q.set("paperId", paperId);
    if (author) q.set("author", author);
    const r = await apiFetch(`/admin/catalog-transfer/export?${q.toString()}`);
    return { blob: await r.blob(), filename: filenameFrom(r.headers.get("content-disposition")) };
  },
  importJson(json: string, dryRun: boolean) {
    return apiFetch(`/admin/catalog-transfer/import?dryRun=${dryRun}`, {
      method: "POST",
      body: json,
    }).then(r => r.json() as Promise<TransferResult>);
  },
};

function filenameFrom(header: string | null) {
  const utf = header?.match(/filename\*=UTF-8''([^;]+)/i)?.[1];
  const plain = header?.match(/filename="?([^";]+)"?/i)?.[1];
  const value = utf ? decodeURIComponent(utf) : plain;
  return value || "hsc-catalog-export.json";
}
