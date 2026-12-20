import { afterEach, describe, expect, it, vi } from "vitest";

const rawJson = vi.fn();
vi.mock("./http", () => ({ rawJson: (...args: unknown[]) => rawJson(...args) }));

import { analyticsEvents } from "./analytics";

describe("analyticsEvents pagination", () => {
  afterEach(() => rawJson.mockReset());

  it("sends zero-based page and page size to the admin events endpoint", async () => {
    rawJson.mockResolvedValue({ items: [], count: 51, page: 2, pageSize: 25, totalPages: 3 });
    const result = await analyticsEvents({ from: "2026-12-01", to: "2026-12-20", page: 2, pageSize: 25 });

    expect(rawJson).toHaveBeenCalledTimes(1);
    const [url] = rawJson.mock.calls[0] as [string];
    const parsed = new URL(url, "https://example.test");
    expect(parsed.pathname).toBe("/analytics/admin/events");
    expect(parsed.searchParams.get("page")).toBe("2");
    expect(parsed.searchParams.get("pageSize")).toBe("25");
    expect(result.totalPages).toBe(3);
  });

  it("keeps filters alongside pagination parameters", async () => {
    rawJson.mockResolvedValue({ items: [], count: 0, page: 0, pageSize: 10, totalPages: 0 });
    await analyticsEvents({ userId: "00000000-0000-0000-0000-000000000001", platform: "WEB", offlineOnly: false, page: 0, pageSize: 10 });

    const [url] = rawJson.mock.calls[0] as [string];
    const parsed = new URL(url, "https://example.test");
    expect(parsed.searchParams.get("userId")).toBe("00000000-0000-0000-0000-000000000001");
    expect(parsed.searchParams.get("platform")).toBe("WEB");
    expect(parsed.searchParams.get("offlineOnly")).toBe("false");
    expect(parsed.searchParams.get("pageSize")).toBe("10");
  });
});
