import { describe, expect, it } from "vitest";
import { createMockHomePatch, createMockHomeSnapshot } from "@/lib/home-mock";
import { batteryTemperatureStatus, batteryTone } from "@/lib/home-data";
import { createHomeStore, mergeHomeData } from "@/lib/home-store";
import { transformMockPatch, transformServerMessage } from "@/lib/home-transport";

describe("shared home data", () => {
  it("applies incremental values by id without discarding other readings", () => {
    const initial = createMockHomeSnapshot(0);
    const next = mergeHomeData(initial, {
      energy: { grid: { power: 825 } },
      temps: [{ id: "batteries-closet", value: 23.6 }],
      water: { pumps: [{ id: "irrigation", on: true }] },
      loads: [{ id: "car", power: 0, state: "off" }],
    });

    expect(next.energy.grid.power).toBe(825);
    expect(next.energy.grid.exported).toBe(5.8);
    expect(next.temps.find((item) => item.id === "batteries-closet")?.value).toBe(23.6);
    expect(next.temps.find((item) => item.id === "outdoor")?.value).toBe(initial.temps[0]?.value);
    expect(next.water.pumps.find((item) => item.id === "well")?.on).toBe(true);
    expect(next.water.pumps.find((item) => item.id === "irrigation")?.on).toBe(true);
    expect(next.loads.find((item) => item.id === "car")?.state).toBe("off");
    expect(next.loads.find((item) => item.id === "heater")?.power).toBe(initial.loads[1]?.power);
  });

  it("does not clear fields explicitly absent from an optional mock patch", () => {
    const initial = createMockHomeSnapshot(0);
    const next = mergeHomeData(initial, { energy: { grid: { power: undefined } } });

    expect(next.energy.grid.power).toBe(initial.energy.grid.power);
  });

  it("notifies store subscribers when a socket patch arrives", () => {
    const store = createHomeStore(createMockHomeSnapshot(0));
    const listener = vi.fn();
    const unsubscribe = store.subscribe(listener);

    store.applyPatch(createMockHomePatch(1));

    expect(listener).toHaveBeenCalledTimes(1);
    expect(store.getSnapshot().data.energy.solar.power).toBe(
      createMockHomeSnapshot(1).energy.solar.power,
    );
    unsubscribe();
  });

  it("replaces the typed server snapshot on both snapshot and update messages", () => {
    const store = createHomeStore(createMockHomeSnapshot(0));
    const initialStatus = {
      energy: {
        solarWatts: 1500,
        solarDiscardedWatts: 50,
        gridWatts: -350,
        homeConsumptionWatts: 2000,
        batteryWatts: -100,
        batterySoc: 72,
      },
      temperatures: {
        batteryCelsius: 24,
        outdoorCelsius: 10,
        batteriesClosetCelsius: 25,
        electronicsClosetCelsius: 28,
        waterHeaterCelsius: 51,
        batteryFanOn: true,
        batteryFanSynchronized: true,
        electronicsFanOn: false,
        electronicsFanSynchronized: false,
        temperatureControllerOffline: false,
        heaterHot: true,
        heaterControllerOffline: false,
      },
    };
    const updatedStatus = {
      energy: {
        solarWatts: 1750,
        solarDiscardedWatts: 25,
        gridWatts: 425,
        homeConsumptionWatts: 2150,
        batteryWatts: 250,
        batterySoc: 54,
      },
      temperatures: {
        ...initialStatus.temperatures,
        batteryCelsius: 38,
        outdoorCelsius: 12,
        batteriesClosetCelsius: 27,
        electronicsClosetCelsius: 30,
        waterHeaterCelsius: 42,
        batteryFanOn: false,
        batteryFanSynchronized: false,
        electronicsFanOn: true,
        electronicsFanSynchronized: true,
        temperatureControllerOffline: true,
        heaterHot: false,
        heaterControllerOffline: true,
      },
    };

    store.applyServerMessage(transformServerMessage({ type: "snapshot", data: initialStatus }));
    expect(store.getSnapshot().systemStatus).toEqual(initialStatus);
    expect(store.getSnapshot().data.energy.solar.power).toBe(initialStatus.energy.solarWatts);
    expect(store.getSnapshot().data.energy.solar.discarded).toBe(
      initialStatus.energy.solarDiscardedWatts,
    );
    expect(store.getSnapshot().data.energy.grid.power).toBe(initialStatus.energy.gridWatts);
    expect(store.getSnapshot().data.energy.home.power).toBe(
      initialStatus.energy.homeConsumptionWatts,
    );
    expect(store.getSnapshot().data.energy.battery).toMatchObject({
      power: initialStatus.energy.batteryWatts,
      soc: initialStatus.energy.batterySoc,
      temp: initialStatus.temperatures.batteryCelsius,
    });
    expect(store.getSnapshot().data.temps).toMatchObject([
      { id: "outdoor", value: 10 },
      {
        id: "batteries-closet",
        value: 25,
        fan: { on: true, synchronized: true },
        status: undefined,
      },
      {
        id: "electronics-closet",
        fan: { on: false, synchronized: false },
        status: "syncing",
      },
      { id: "battery-temperature", value: 24 },
      { id: "water-heater", value: 51, heaterState: "hot" },
    ]);

    store.applyServerMessage(transformServerMessage({ type: "update", data: updatedStatus }));
    expect(store.getSnapshot().systemStatus).toEqual(updatedStatus);
    expect(store.getSnapshot().data.energy.solar.power).toBe(updatedStatus.energy.solarWatts);
    expect(store.getSnapshot().data.energy.solar.discarded).toBe(
      updatedStatus.energy.solarDiscardedWatts,
    );
    expect(store.getSnapshot().data.energy.grid.power).toBe(updatedStatus.energy.gridWatts);
    expect(store.getSnapshot().data.energy.home.power).toBe(
      updatedStatus.energy.homeConsumptionWatts,
    );
    expect(store.getSnapshot().data.energy.battery).toMatchObject({
      power: updatedStatus.energy.batteryWatts,
      soc: updatedStatus.energy.batterySoc,
      temp: updatedStatus.temperatures.batteryCelsius,
    });
    expect(store.getSnapshot().data.temps).toMatchObject([
      { id: "outdoor", value: 12, status: "error" },
      {
        id: "batteries-closet",
        value: 27,
        fan: { on: false, synchronized: false },
        status: "error",
      },
      {
        id: "electronics-closet",
        value: 30,
        fan: { on: true, synchronized: true },
        status: "error",
      },
      { id: "battery-temperature", value: 38 },
      { id: "water-heater", value: 42, heaterState: "cold", status: "error" },
    ]);
  });

  it("validates live server messages and mock patches", () => {
    expect(
      transformServerMessage({
        type: "update",
        data: {
          energy: {
            solarWatts: 1500,
            solarDiscardedWatts: 50,
            gridWatts: -350,
            homeConsumptionWatts: 2000,
            batteryWatts: -100,
            batterySoc: 72,
          },
          temperatures: {
            batteryCelsius: 24,
            outdoorCelsius: 10,
            batteriesClosetCelsius: 25,
            electronicsClosetCelsius: 28,
            waterHeaterCelsius: 51,
            batteryFanOn: true,
            batteryFanSynchronized: true,
            electronicsFanOn: false,
            electronicsFanSynchronized: false,
            temperatureControllerOffline: false,
            heaterHot: true,
            heaterControllerOffline: false,
          },
        },
      }).data.energy.solarWatts,
    ).toBe(1500);
    expect(transformMockPatch({ energy: { grid: { power: -950 } } }).energy?.grid?.power).toBe(
      -950,
    );
    expect(() =>
      transformServerMessage({
        type: "update",
        data: {
          energy: {
            solarWatts: "bad",
            solarDiscardedWatts: 50,
            gridWatts: -350,
            homeConsumptionWatts: 2000,
            batteryWatts: -100,
            batterySoc: 72,
          },
          temperatures: { batteryCelsius: 24 },
        },
      }),
    ).toThrow();
    expect(() =>
      transformMockPatch({ water: { reservoirs: [{ id: "tank", pct: 140 }] } }),
    ).toThrow();
  });

  it("chooses battery colors and temperature status at the requested thresholds", () => {
    expect(batteryTone(1, 20)).toBe("home");
    expect(batteryTone(-1, 56)).toBe("info");
    expect(batteryTone(-1, 55)).toBe("warning");
    expect(batteryTone(-1, 40)).toBe("warning");
    expect(batteryTone(-1, 39)).toBe("destructive");

    expect(batteryTemperatureStatus(15)).toBeUndefined();
    expect(batteryTemperatureStatus(35)).toBeUndefined();
    expect(batteryTemperatureStatus(5)).toBe("warning");
    expect(batteryTemperatureStatus(14.9)).toBe("warning");
    expect(batteryTemperatureStatus(35.1)).toBe("warning");
    expect(batteryTemperatureStatus(45)).toBe("warning");
    expect(batteryTemperatureStatus(4.9)).toBe("error");
    expect(batteryTemperatureStatus(45.1)).toBe("error");
  });
});
