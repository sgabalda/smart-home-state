import { afterEach, describe, expect, it, vi } from "vitest";
import { connectHomeSocket } from "@/lib/home-socket";

afterEach(() => {
  vi.useRealTimers();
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
  it("does not reset reconnect backoff when a connection closes shortly after opening", () => {
    vi.useFakeTimers();
    vi.stubEnv("VITE_HOME_WS_URL", "ws://localhost:8080/ws");

    class WebSocketMock {
      static instances: WebSocketMock[] = [];

      onopen: ((event: Event) => void) | null = null;
      onmessage: ((event: MessageEvent) => void) | null = null;
      onerror: ((event: Event) => void) | null = null;
      onclose: ((event: CloseEvent) => void) | null = null;

      close = vi.fn();

      constructor() {
        WebSocketMock.instances.push(this);
      }

      open() {
        this.onopen?.(new Event("open"));
      }

      disconnect() {
        this.onclose?.(new CloseEvent("close"));
      }
    }

    vi.stubGlobal("WebSocket", WebSocketMock);

    const disconnect = connectHomeSocket({
      onStatus: vi.fn(),
      onPatch: vi.fn(),
      onMessage: vi.fn(),
    });

    // First connection attempt.
    const firstSocket = WebSocketMock.instances[0]!;

    // First attempt fails.
    firstSocket.disconnect();

    // First retry happens after 1 second.
    vi.advanceTimersByTime(1000);

    expect(WebSocketMock.instances).toHaveLength(2);

    // Second connection succeeds.
    const secondSocket = WebSocketMock.instances[1]!;
    secondSocket.open();

    // Connection drops before the 10-second stability period.
    vi.advanceTimersByTime(9_999);
    secondSocket.disconnect();

    // The next retry should use exponential backoff (2 seconds).
    vi.advanceTimersByTime(1999);

    expect(WebSocketMock.instances).toHaveLength(2);

    vi.advanceTimersByTime(1);

    expect(WebSocketMock.instances).toHaveLength(3);

    disconnect();
  });
});
