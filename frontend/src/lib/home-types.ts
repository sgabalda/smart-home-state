import type { SystemStatus } from "@/generated/api-types";

export type Status = "syncing" | "warning" | "error";
export type LoadState = "on" | "off" | "disabled";

export type LiveReading = {
  power: number;
  status: Status | undefined;
};

export type PowerReading = LiveReading & { today: number };
export type EnergyTone = "solar" | "grid" | "battery" | "home" | "info" | "warning" | "destructive";

export type HomeData = {
  energy: {
    solar: PowerReading & { discarded: number };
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
    fan?: { on: boolean; synchronized: boolean };
    heaterState?: "hot" | "cold";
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

type OptionalFields<T> = { [K in keyof T]?: T[K] | undefined };
type ItemPatch<T extends { id: string }> = OptionalFields<Omit<T, "id">> & Pick<T, "id">;

/** Canonical internal patch format; arrays merge by id instead of replacing the list. */
export type HomeDataPatch = {
  energy?:
    | OptionalFields<{
        [K in keyof HomeData["energy"]]: OptionalFields<HomeData["energy"][K]>;
      }>
    | undefined;
  temps?: Array<ItemPatch<HomeData["temps"][number]>> | undefined;
  water?:
    | OptionalFields<{
        reservoirs?: Array<ItemPatch<HomeData["water"]["reservoirs"][number]>> | undefined;
        pumps?: Array<ItemPatch<HomeData["water"]["pumps"][number]>> | undefined;
      }>
    | undefined;
  loads?: Array<ItemPatch<HomeData["loads"][number]>> | undefined;
};

export type HomeConnectionStatus =
  "connecting" | "connected" | "reconnecting" | "disconnected" | "error" | "mock";

export type { SystemStatus };
