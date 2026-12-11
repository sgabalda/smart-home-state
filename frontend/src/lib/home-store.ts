import { createContext, useContext, useSyncExternalStore } from "react";
import type { HomeConnectionStatus, HomeData, HomeDataPatch } from "./home-types";

type HomeState = {
  data: HomeData;
  status: HomeConnectionStatus;
};

function mergeById<T extends { id: string }>(
  current: T[],
  patches: Array<Partial<Omit<T, "id">> & Pick<T, "id">> | undefined,
): T[] {
  if (!patches?.length) return current;
  const byId = new Map(patches.map((patch) => [patch.id, patch]));
  let changed = false;
  const next = current.map((item) => {
    const patch = byId.get(item.id);
    if (!patch) return item;
    changed = true;
    return { ...item, ...patch };
  });
  return changed ? next : current;
}

/** Pure canonical patch reducer, shared by mock and real socket messages. */
export function mergeHomeData(current: HomeData, patch: HomeDataPatch): HomeData {
  const energyPatch = patch.energy;
  const waterPatch = patch.water;

  return {
    energy: energyPatch
      ? {
          solarEast: { ...current.energy.solarEast, ...energyPatch.solarEast },
          solarWest: { ...current.energy.solarWest, ...energyPatch.solarWest },
          grid: { ...current.energy.grid, ...energyPatch.grid },
          battery: { ...current.energy.battery, ...energyPatch.battery },
          home: { ...current.energy.home, ...energyPatch.home },
        }
      : current.energy,
    temps: mergeById(current.temps, patch.temps),
    water: waterPatch
      ? {
          reservoirs: mergeById(current.water.reservoirs, waterPatch.reservoirs),
          pumps: mergeById(current.water.pumps, waterPatch.pumps),
        }
      : current.water,
    loads: mergeById(current.loads, patch.loads),
  };
}

export function createHomeStore(initialData: HomeData) {
  let state: HomeState = { data: initialData, status: "connecting" };
  const listeners = new Set<() => void>();
  const emit = () => listeners.forEach((listener) => listener());

  return {
    subscribe: (listener: () => void) => {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    getSnapshot: () => state,
    getServerSnapshot: () => state,
    replaceData: (data: HomeData) => {
      state = { ...state, data };
      emit();
    },
    setStatus: (status: HomeConnectionStatus) => {
      if (state.status === status) return;
      state = { ...state, status };
      emit();
    },
    applyPatch: (patch: HomeDataPatch) => {
      state = { ...state, data: mergeHomeData(state.data, patch) };
      emit();
    },
  };
}

export type HomeStore = ReturnType<typeof createHomeStore>;
export const HomeStoreContext = createContext<HomeStore | null>(null);

function useHomeStore(): HomeStore {
  const store = useContext(HomeStoreContext);
  if (!store) throw new Error("useLiveHome must be used inside HomeProvider");
  return store;
}

function useHomeState(): HomeState {
  const store = useHomeStore();
  return useSyncExternalStore(store.subscribe, store.getSnapshot, store.getServerSnapshot);
}

export function useHomeData(): HomeData {
  return useHomeState().data;
}

export function useHomeConnection(): HomeConnectionStatus {
  return useHomeState().status;
}
