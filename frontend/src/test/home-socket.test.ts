import { afterEach, describe, expect, it, vi } from "vitest";
import { connectHomeSocket } from "@/lib/home-socket";

afterEach(() => {
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
});

describe("home WebSocket connection", () => {
  it("resolves a same-origin path to the matching WebSocket protocol", () => {
    vi.stubEnv("VITE_HOME_WS_URL", "/ws");
    class WebSocketMock {
      static latest: WebSocketMock | undefined;
      static url: string | undefined;
      onopen = null;
      onmessage = null;
      onerror = null;
      onclose = null;
      close = vi.fn();

      constructor(url: string) {
        WebSocketMock.url = url;
        WebSocketMock.latest = this;
      }
    }
    vi.stubGlobal("WebSocket", WebSocketMock);

    const disconnect = connectHomeSocket({
      onStatus: vi.fn(),
      onPatch: vi.fn(),
      onMessage: vi.fn(),
    });

    const expectedUrl = new URL("/ws", window.location.href);
    expectedUrl.protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
    expect(WebSocketMock.url).toBe(expectedUrl.toString());

    disconnect();
    expect(WebSocketMock.latest?.close).toHaveBeenCalledOnce();
  });
});
