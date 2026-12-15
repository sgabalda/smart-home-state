import { createMockHomePatch } from "./home-mock";
import { transformMockPatch, transformServerMessage } from "./home-transport";
import type { ServerMessage } from "@/generated/api-types";
import type { HomeConnectionStatus, HomeDataPatch } from "./home-types";

const CONNECTION_STABLE_PERIOD = 10_000;

let stableTimer: number | undefined;

type SocketCallbacks = {
  onStatus: (status: HomeConnectionStatus) => void;
  onPatch: (patch: HomeDataPatch) => void;
  onMessage: (message: ServerMessage) => void;
};

function toWebSocketUrl(url: string): string {
  const resolved = new URL(url, window.location.href);
  if (resolved.protocol === "http:") resolved.protocol = "ws:";
  if (resolved.protocol === "https:") resolved.protocol = "wss:";
  return resolved.toString();
}

function connectMockSocket(callbacks: SocketCallbacks): () => void {
  let tick = 0;
  callbacks.onStatus("mock");

  const interval = window.setInterval(() => {
    tick += 1;
    // Mock messages go through the same parser and store path as real messages.
    callbacks.onPatch(transformMockPatch(createMockHomePatch(tick)));
  }, 3000);

  return () => window.clearInterval(interval);
}

function connectRealSocket(url: string, callbacks: SocketCallbacks): () => void {
  let disposed = false;
  let socket: WebSocket | undefined;
  let retryTimer: number | undefined;
  let retryCount = 0;

  const scheduleReconnect = () => {
    if (disposed || retryTimer !== undefined) return;
    const delay = Math.min(1000 * 2 ** retryCount, 15_000);
    retryCount += 1;
    callbacks.onStatus("disconnected");
    retryTimer = window.setTimeout(() => {
      retryTimer = undefined;
      open();
    }, delay);
  };

  const open = () => {
    if (disposed) return;
    callbacks.onStatus(retryCount === 0 ? "connecting" : "reconnecting");

    let nextSocket: WebSocket;
    try {
      nextSocket = new WebSocket(toWebSocketUrl(url));
    } catch {
      scheduleReconnect();
      return;
    }
    socket = nextSocket;

    nextSocket.onopen = () => {
      if (socket !== nextSocket || disposed) return;

      callbacks.onStatus("connected");

      // Only reset backoff after a stable connection.
      stableTimer = window.setTimeout(() => {
        if (socket === nextSocket && nextSocket.readyState === WebSocket.OPEN && !disposed) {
          retryCount = 0;
        }

        stableTimer = undefined;
      }, CONNECTION_STABLE_PERIOD);
    };
    nextSocket.onmessage = (event) => {
      if (socket !== nextSocket || disposed) return;
      try {
        const raw: unknown = JSON.parse(String(event.data));
        callbacks.onMessage(transformServerMessage(raw));
        callbacks.onStatus("connected");
      } catch (error) {
        callbacks.onStatus("error");
        console.error("Ignored an invalid home WebSocket message.", error);
      }
    };
    nextSocket.onerror = () => {
      if (socket === nextSocket && !disposed) callbacks.onStatus("error");
    };
    nextSocket.onclose = () => {
      if (socket !== nextSocket || disposed) return;

      if (stableTimer !== undefined) {
        window.clearTimeout(stableTimer);
        stableTimer = undefined;
      }

      socket = undefined;
      scheduleReconnect();
    };
  };

  open();

  return () => {
    disposed = true;
    if (retryTimer !== undefined) window.clearTimeout(retryTimer);
    if (stableTimer !== undefined) {
      window.clearTimeout(stableTimer);
    }
    if (socket) {
      socket.onopen = null;
      socket.onmessage = null;
      socket.onerror = null;
      socket.onclose = null;
      socket.close();
    }
  };
}

/** One shared connection per HomeProvider, started only after browser hydration. */
export function connectHomeSocket(callbacks: SocketCallbacks): () => void {
  const url = import.meta.env["VITE_HOME_WS_URL"]?.trim();
  return url ? connectRealSocket(url, callbacks) : connectMockSocket(callbacks);
}
