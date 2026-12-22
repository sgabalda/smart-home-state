import { useHomeData } from "./home-store";
import type { EnergyTone, HomeData, Status } from "./home-types";

export type { LoadState, Status } from "./home-types";
export type { EnergyTone } from "./home-types";
export type Period = "24h" | "7d" | "30d";
export type SettingField = {
  key: string;
  label: string;
  kind: "number" | "switch" | "select";
  value: number | boolean | string;
  unit?: string;
  options?: string[];
};

/** Existing pages keep this API; data now comes from the shared bootstrap/socket store. */
export function useLiveHome(): HomeData {
  return useHomeData();
}

export const fmtW = (w: number) =>
  Math.abs(w) >= 1000 ? `${(w / 1000).toFixed(2)} kW` : `${Math.round(w)} W`;

export const energyToneText: Record<EnergyTone, string> = {
  solar: "text-solar",
  grid: "text-grid",
  battery: "text-battery",
  home: "text-primary",
  info: "text-info",
  warning: "text-warning",
  destructive: "text-destructive",
};

export function batteryTone(
  power: number,
  soc: number,
): "home" | "info" | "warning" | "destructive" {
  if (power > 0) return "home";
  if (soc > 55) return "info";
  if (soc >= 40) return "warning";
  return "destructive";
}

export function batteryTemperatureStatus(temperature: number): Status | undefined {
  if (temperature >= 15 && temperature <= 35) return undefined;
  if ((temperature >= 5 && temperature < 15) || (temperature > 35 && temperature <= 45))
    return "warning";
  return "error";
}

/** Deterministic history series for charts. */
export function series(
  seed: number,
  period: Period,
  base: number,
  amp: number,
  min = -Infinity,
  max = Infinity,
) {
  const n = period === "24h" ? 48 : period === "7d" ? 84 : 30;
  const out: { label: string; value: number }[] = [];
  for (let i = 0; i < n; i++) {
    const phase = period === "30d" ? i / 4 : (i / (period === "24h" ? 48 : 12)) * Math.PI * 2;
    const noise = Math.sin(i * 12.9898 + seed * 78.233) * 0.25;
    const v = Math.min(
      max,
      Math.max(min, base + amp * (Math.sin(phase - Math.PI / 2 + seed) + noise)),
    );
    const label =
      period === "24h"
        ? `${String(Math.floor(i / 2)).padStart(2, "0")}:${i % 2 ? "30" : "00"}`
        : period === "7d"
          ? `D${Math.floor(i / 12) + 1} ${String((i % 12) * 2).padStart(2, "0")}h`
          : `Day ${i + 1}`;
    out.push({ label, value: Math.round(v * 10) / 10 });
  }
  return out;
}

export const chartMeta: Record<
  string,
  {
    title: string;
    seed: number;
    base: number;
    amp: number;
    unit: string;
    min?: number;
    max?: number;
  }
> = {
  solar: { title: "Solar production", seed: 1, base: 3050, amp: 1200, unit: "W", min: 0 },
  grid: { title: "Grid power (+import / −export)", seed: 3, base: 0, amp: 1500, unit: "W" },
  battery: {
    title: "Battery state of charge",
    seed: 4,
    base: 60,
    amp: 30,
    unit: "%",
    min: 0,
    max: 100,
  },
  home: { title: "Home consumption", seed: 5, base: 1800, amp: 900, unit: "W", min: 200 },
  tank: { title: "Tank level", seed: 6, base: 65, amp: 15, unit: "%", min: 0, max: 100 },
  pond: { title: "Pond level", seed: 7, base: 45, amp: 10, unit: "%", min: 0, max: 100 },
  car: { title: "Car charger power", seed: 8, base: 2000, amp: 2500, unit: "W", min: 0 },
  heater: { title: "Water heater power", seed: 9, base: 700, amp: 900, unit: "W", min: 0 },
  stove: { title: "Infrared stove power", seed: 10, base: 400, amp: 800, unit: "W", min: 0 },
  pool: { title: "Pool pump power", seed: 11, base: 300, amp: 400, unit: "W", min: 0 },
  outdoor: { title: "Outdoor temperature", seed: 12, base: 9, amp: 8, unit: "°C" },
  "batteries-closet": {
    title: "Batteries closet temperature",
    seed: 13,
    base: 25,
    amp: 4,
    unit: "°C",
  },
  "electronics-closet": {
    title: "Electronics closet temperature",
    seed: 14,
    base: 30,
    amp: 3,
    unit: "°C",
  },
  "battery-temperature": {
    title: "Battery temperature",
    seed: 16,
    base: 25,
    amp: 3,
    unit: "°C",
  },
  "water-heater": { title: "Water heater temperature", seed: 15, base: 50, amp: 8, unit: "°C" },
};

const loadSettings = (max: number): SettingField[] => [
  { key: "enabled", label: "Automatic control", kind: "switch", value: true },
  {
    key: "mode",
    label: "Mode",
    kind: "select",
    value: "Solar surplus",
    options: ["Solar surplus", "Schedule", "Always on"],
  },
  { key: "minSurplus", label: "Minimum surplus to start", kind: "number", value: 500, unit: "W" },
  { key: "maxPower", label: "Maximum power", kind: "number", value: max, unit: "W" },
  { key: "priority", label: "Priority", kind: "number", value: 1 },
];

export const settingsFor: Record<string, SettingField[]> = {
  outdoor: [{ key: "target", label: "Temperature target", kind: "number", value: 20, unit: "°C" }],
  "batteries-closet": [
    { key: "target", label: "Temperature target", kind: "number", value: 25, unit: "°C" },
  ],
  "electronics-closet": [
    { key: "target", label: "Temperature target", kind: "number", value: 30, unit: "°C" },
  ],
  "battery-temperature": [
    { key: "target", label: "Temperature target", kind: "number", value: 25, unit: "°C" },
  ],
  "water-heater": [
    { key: "target", label: "Temperature target", kind: "number", value: 40, unit: "°C" },
  ],
  solar: [
    { key: "peak", label: "Peak power", kind: "number", value: 5400, unit: "Wp" },
    { key: "alerts", label: "Low production alerts", kind: "switch", value: true },
  ],
  grid: [
    { key: "contract", label: "Contracted power", kind: "number", value: 5750, unit: "W" },
    { key: "export", label: "Allow export", kind: "switch", value: true },
    { key: "exportLimit", label: "Export limit", kind: "number", value: 3000, unit: "W" },
  ],
  battery: [
    { key: "minSoc", label: "Minimum SoC", kind: "number", value: 15, unit: "%" },
    { key: "maxSoc", label: "Maximum SoC", kind: "number", value: 95, unit: "%" },
    { key: "gridCharge", label: "Charge from grid", kind: "switch", value: false },
    {
      key: "mode",
      label: "Mode",
      kind: "select",
      value: "Self-consumption",
      options: ["Self-consumption", "Backup", "Time of use"],
    },
  ],
  home: [{ key: "alert", label: "High consumption alert", kind: "number", value: 5000, unit: "W" }],
  tank: [
    { key: "capacity", label: "Capacity", kind: "number", value: 5000, unit: "L" },
    { key: "low", label: "Low level alert", kind: "number", value: 20, unit: "%" },
    { key: "autoFill", label: "Auto-fill from well", kind: "switch", value: true },
  ],
  pond: [
    { key: "capacity", label: "Capacity", kind: "number", value: 12000, unit: "L" },
    { key: "low", label: "Low level alert", kind: "number", value: 30, unit: "%" },
    { key: "irrigation", label: "Use for irrigation", kind: "switch", value: true },
  ],
  car: loadSettings(7400),
  heater: loadSettings(2000),
  stove: loadSettings(1200),
  pool: loadSettings(750),
};
