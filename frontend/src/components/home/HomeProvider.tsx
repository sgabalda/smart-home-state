import { useEffect, useState, type ReactNode } from "react";
import { connectHomeSocket } from "@/lib/home-socket";
import { loadHomeSnapshot } from "@/lib/home-api";
import { createMockHomeSnapshot } from "@/lib/home-mock";
import { createHomeStore, HomeStoreContext } from "@/lib/home-store";

export function HomeProvider({ children }: { children: ReactNode }) {
  // One store survives client navigation; network activity starts only after hydration.
  const [store] = useState(() => createHomeStore(createMockHomeSnapshot(0)));

  useEffect(() => {
    const controller = new AbortController();
    let disconnect: (() => void) | undefined;

    async function start() {
      try {
        const { snapshot } = await loadHomeSnapshot(controller.signal);
        if (controller.signal.aborted) return;
        store.replaceData(snapshot);
      } catch {
        if (controller.signal.aborted) return;
        store.setStatus("error");
      }
      // Bootstrap first so a late HTTP response cannot overwrite newer socket values.
      disconnect = connectHomeSocket({ onStatus: store.setStatus, onPatch: store.applyPatch });
    }
    void start();

    return () => {
      controller.abort();
      disconnect?.();
    };
  }, [store]);

  return <HomeStoreContext.Provider value={store}>{children}</HomeStoreContext.Provider>;
}
