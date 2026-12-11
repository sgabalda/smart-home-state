import { createMockHomeSnapshot } from "./home-mock";
import { transformHttpData } from "./home-transport";
import type { HomeBootstrap } from "./home-types";

/** Browser-only bootstrap, called after hydration. No secret credentials belong here. */
export async function loadHomeSnapshot(signal: AbortSignal): Promise<HomeBootstrap> {
  const url = import.meta.env["VITE_HOME_API_URL"]?.trim();
  if (!url) {
    return { snapshot: transformHttpData(createMockHomeSnapshot(0)), source: "mock" };
  }

  const response = await fetch(url, {
    headers: { Accept: "application/json" },
    signal: AbortSignal.any([signal, AbortSignal.timeout(5000)]),
    credentials: "same-origin",
  });
  if (!response.ok) throw new Error(`Home API responded with HTTP ${response.status}`);
  return { snapshot: transformHttpData(await response.json()), source: "http" };
}
