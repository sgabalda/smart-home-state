import type { HomeData, HomeDataPatch } from "./home-types";

const jit = (tick: number, value: number, seed: number, pct = 0.06) =>
  Math.round(value * (1 + pct * Math.sin(tick * 0.9 + seed)));

/** Deterministic so the server snapshot and the first client render match. */
export function createMockHomeSnapshot(tick = 0): HomeData {
  const solarEast = jit(tick, 1840, 1);
  const solarWest = jit(tick, 1210, 2);
  const grid = jit(tick, -420, 3, 0.2); // + import, - export
  const battery = jit(tick, -650, 4, 0.1); // + discharging, - charging
  const home = solarEast + solarWest + grid + battery;
  const car = jit(tick, 3680, 5, 0.02);
  const heater = jit(tick, 1500, 6, 0.03);

  return {
    energy: {
      solarEast: { power: solarEast, today: 6.2, status: undefined },
      solarWest: { power: solarWest, today: 4.1, status: undefined },
      grid: { power: grid, imported: 3.4, exported: 5.8, status: "warning" },
      battery: {
        power: battery,
        soc: 72,
        temp: 24.3,
        charged: 4.1,
        discharged: 2.3,
        status: "syncing",
      },
      home: { power: home, today: 9.6, status: undefined },
    },
    temps: [
      { id: "indoor", label: "Indoor", value: 21.4 + 0.1 * Math.sin(tick), status: undefined },
      {
        id: "outdoor",
        label: "Outdoor",
        value: 8.7 + 0.2 * Math.sin(tick + 1),
        status: "warning",
      },
      { id: "dhw", label: "Hot water", value: 54.2 + 0.3 * Math.sin(tick + 2), status: undefined },
    ],
    water: {
      reservoirs: [
        { id: "tank", label: "Tank", capacity: 5000, height: 2, pct: 68, status: undefined },
        { id: "pond", label: "Pond", capacity: 12000, height: 1.5, pct: 41, status: "warning" },
      ],
      pumps: [
        { id: "well", label: "Well pump", on: true },
        { id: "irrigation", label: "Irrigation pump", on: false },
      ],
    },
    loads: [
      { id: "car", label: "Car charger", state: "on", power: car, today: 11.2, status: undefined },
      {
        id: "heater",
        label: "Water heater",
        state: "on",
        power: heater,
        today: 3.1,
        status: undefined,
      },
      {
        id: "stove",
        label: "Infrared stove",
        state: "off",
        power: 0,
        today: 1.4,
        status: "syncing",
      },
      { id: "pool", label: "Pool pump", state: "disabled", power: 0, today: 0, status: "error" },
    ],
  };
}

/** A mock incremental message: only values that vary over time are included. */
export function createMockHomePatch(tick: number): HomeDataPatch {
  const snapshot = createMockHomeSnapshot(tick);
  return {
    energy: {
      solarEast: { power: snapshot.energy.solarEast.power },
      solarWest: { power: snapshot.energy.solarWest.power },
      grid: { power: snapshot.energy.grid.power },
      battery: { power: snapshot.energy.battery.power },
      home: { power: snapshot.energy.home.power },
    },
    temps: snapshot.temps.map(({ id, value }) => ({ id, value })),
    loads: snapshot.loads.map(({ id, power }) => ({ id, power })),
  };
}
