import { createContext, useContext, useSyncExternalStore } from "react";
import type { ServerMessage } from "@/generated/api-types";
import type {
  HomeConnectionStatus,
  HomeData,
  HomeDataPatch,
  Status,
  SystemStatus,
} from "./home-types";
import { getMessage } from "./i18n";

type HomeState = {
  data: HomeData;
  status: HomeConnectionStatus;
  systemStatus: SystemStatus | null;
};

type OptionalFields<T> = { [K in keyof T]?: T[K] | undefined };

function mergeDefined<T extends object, P extends object>(current: T, patch: P | undefined): T {
  if (!patch) return current;
  return {
    ...current,
    ...Object.fromEntries(Object.entries(patch).filter(([, value]) => value !== undefined)),
  };
}

function mergeById<T extends { id: string }>(
  current: T[],
  patches: Array<OptionalFields<Omit<T, "id">> & Pick<T, "id">> | undefined,
): T[] {
  if (!patches?.length) return current;
  const byId = new Map(patches.map((patch) => [patch.id, patch]));
  let changed = false;
  const next = current.map((item) => {
    const patch = byId.get(item.id);
    if (!patch) return item;
    changed = true;
    return mergeDefined(item, patch);
  });
  return changed ? next : current;
}

function fanSyncStatus(offline: boolean, synchronized: boolean): Status | undefined {
  if (offline) return "error";
  return synchronized ? undefined : "syncing";
}

/** Pure canonical patch reducer, shared by mock and real socket messages. */
export function mergeHomeData(current: HomeData, patch: HomeDataPatch): HomeData {
  const energyPatch = patch.energy;
  const waterPatch = patch.water;

  return {
    energy: energyPatch
      ? {
          solar: mergeDefined(current.energy.solar, energyPatch.solar),
          grid: mergeDefined(current.energy.grid, energyPatch.grid),
          battery: mergeDefined(current.energy.battery, energyPatch.battery),
          home: mergeDefined(current.energy.home, energyPatch.home),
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
  let state: HomeState = { data: initialData, status: "connecting", systemStatus: null };
  const listeners = new Set<() => void>();
  const emit = () => listeners.forEach((listener) => listener());

  return {
    subscribe: (listener: () => void) => {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    getSnapshot: () => state,
    getServerSnapshot: () => state,
    setStatus: (status: HomeConnectionStatus) => {
      if (state.status === status) return;
      state = { ...state, status };
      emit();
    },
    applyPatch: (patch: HomeDataPatch) => {
      state = { ...state, data: mergeHomeData(state.data, patch) };
      emit();
    },
    applyServerMessage: (message: ServerMessage) => {
      state = {
        ...state,
        data: {
          ...state.data,
          energy: {
            ...state.data.energy,
            solar: {
              ...state.data.energy.solar,
              power: message.data.energy.solarWatts,
              discarded: message.data.energy.solarDiscardedWatts,
            },
            grid: {
              ...state.data.energy.grid,
              power: message.data.energy.gridWatts,
            },
            battery: {
              ...state.data.energy.battery,
              power: message.data.energy.batteryWatts,
              soc: message.data.energy.batterySoc,
              temp: message.data.temperatures.batteryCelsius,
            },
            home: {
              ...state.data.energy.home,
              power: message.data.energy.homeConsumptionWatts,
            },
          },
          temps: [
            {
              id: "outdoor",
              label: getMessage("en", "itemOutdoor"),
              value: message.data.temperatures.outdoorCelsius,
              status: message.data.temperatures.temperatureControllerOffline ? "error" : undefined,
            },
            {
              id: "batteries-closet",
              label: getMessage("en", "itemBatteriesCloset"),
              value: message.data.temperatures.batteriesClosetCelsius,
              status: fanSyncStatus(
                message.data.temperatures.temperatureControllerOffline,
                message.data.temperatures.batteryFanSynchronized,
              ),
              fan: {
                on: message.data.temperatures.batteryFanOn,
                synchronized: message.data.temperatures.batteryFanSynchronized,
              },
            },
            {
              id: "electronics-closet",
              label: getMessage("en", "itemElectronicsCloset"),
              value: message.data.temperatures.electronicsClosetCelsius,
              status: fanSyncStatus(
                message.data.temperatures.temperatureControllerOffline,
                message.data.temperatures.electronicsFanSynchronized,
              ),
              fan: {
                on: message.data.temperatures.electronicsFanOn,
                synchronized: message.data.temperatures.electronicsFanSynchronized,
              },
            },
            {
              id: "battery-temperature",
              label: getMessage("en", "battery"),
              value: message.data.temperatures.batteryCelsius,
              status: undefined,
            },
            {
              id: "water-heater",
              label: getMessage("en", "itemWaterHeater"),
              value: message.data.temperatures.waterHeaterCelsius,
              status: message.data.temperatures.heaterControllerOffline ? "error" : undefined,
              heaterState: message.data.temperatures.heaterHot ? "hot" : "cold",
            },
          ],
        },
        systemStatus: message.data,
      };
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

export function useSystemStatus(): SystemStatus | null {
  return useHomeState().systemStatus;
}
