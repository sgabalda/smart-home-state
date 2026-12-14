import { useEffect, useState, type ReactNode } from "react";
import { connectHomeSocket } from "@/lib/home-socket";
import { createMockHomeSnapshot } from "@/lib/home-mock";
import { createHomeStore, HomeStoreContext } from "@/lib/home-store";

export function HomeProvider({ children }: { children: ReactNode }) {
  // One store survives client navigation; network activity starts only after hydration.
  const [store] = useState(() => createHomeStore(createMockHomeSnapshot(0)));

  useEffect(() => {
    return connectHomeSocket({
      onStatus: store.setStatus,
      onPatch: store.applyPatch,
      onMessage: store.applyServerMessage,
    });
  }, [store]);

  return <HomeStoreContext.Provider value={store}>{children}</HomeStoreContext.Provider>;
}
