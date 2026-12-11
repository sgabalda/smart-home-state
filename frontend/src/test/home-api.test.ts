import { afterEach, describe, expect, it, vi } from "vitest";
import { loadHomeSnapshot } from "@/lib/home-api";
import { createMockHomeSnapshot } from "@/lib/home-mock";

afterEach(() => {
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
});

describe("browser HTTP bootstrap", () => {
  it("uses mocks without making a request when no public URL is configured", async () => {
    vi.stubEnv("VITE_HOME_API_URL", "");
    const fetchMock = vi.fn();
    vi.stubGlobal("fetch", fetchMock);
    const result = await loadHomeSnapshot(new AbortController().signal);
    expect(result.source).toBe("mock");
    expect(result.snapshot.energy.battery.soc).toBe(72);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("loads and validates the configured HTTP snapshot in the browser", async () => {
    vi.stubEnv("VITE_HOME_API_URL", "/api/snapshot");
    const snapshot = createMockHomeSnapshot(0);
    snapshot.energy.grid.power = 825;
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify(snapshot)));
    vi.stubGlobal("fetch", fetchMock);
    const result = await loadHomeSnapshot(new AbortController().signal);
    expect(result.source).toBe("http");
    expect(result.snapshot.energy.grid.power).toBe(825);
    expect(fetchMock).toHaveBeenCalledWith(
      "/api/snapshot",
      expect.objectContaining({
        credentials: "same-origin",
        headers: { Accept: "application/json" },
        signal: expect.any(AbortSignal),
      }),
    );
  });

  it("rejects unsuccessful HTTP responses", async () => {
    vi.stubEnv("VITE_HOME_API_URL", "/api/snapshot");
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(new Response(null, { status: 503 })));
    await expect(loadHomeSnapshot(new AbortController().signal)).rejects.toThrow("HTTP 503");
  });
});
