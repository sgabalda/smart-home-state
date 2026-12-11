export type Status = "syncing" | "warning" | "error";
export type LoadState = "on" | "off" | "disabled";

export type LiveReading = {
  power: number;
  status: Status | undefined;
};

export type PowerReading = LiveReading & { today: number };

export type HomeData = {
  energy: {
    solarEast: PowerReading;
    solarWest: PowerReading;
    grid: LiveReading & { imported: number; exported: number };
    battery: LiveReading & {
      soc: number;
      temp: number;
      charged: number;
      discharged: number;
    };
    home: PowerReading;
  };
  temps: Array<{
    id: string;
    label: string;
    value: number;
    status: Status | undefined;
  }>;
  water: {
    reservoirs: Array<{
      id: string;
      label: string;
      capacity: number;
      height: number;
      pct: number;
      status: Status | undefined;
    }>;
    pumps: Array<{ id: string; label: string; on: boolean }>;
  };
  loads: Array<{
    id: string;
    label: string;
    state: LoadState;
    power: number;
    today: number;
    status: Status | undefined;
  }>;
};

type ItemPatch<T extends { id: string }> = Partial<Omit<T, "id">> & Pick<T, "id">;

/** Canonical internal patch format; arrays merge by id instead of replacing the list. */
export type HomeDataPatch = {
  energy?: {
    [K in keyof HomeData["energy"]]?: Partial<HomeData["energy"][K]>;
  };
  temps?: Array<ItemPatch<HomeData["temps"][number]>>;
  water?: {
    reservoirs?: Array<ItemPatch<HomeData["water"]["reservoirs"][number]>>;
    pumps?: Array<ItemPatch<HomeData["water"]["pumps"][number]>>;
  };
  loads?: Array<ItemPatch<HomeData["loads"][number]>>;
};

export type HomeConnectionStatus =
  "connecting" | "connected" | "reconnecting" | "disconnected" | "error" | "mock";

export type HomeBootstrap = {
  snapshot: HomeData;
  source: "mock" | "http";
};
