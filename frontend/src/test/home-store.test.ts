import { describe, expect, it } from "vitest";
import { createMockHomePatch, createMockHomeSnapshot } from "@/lib/home-mock";
import { createHomeStore, mergeHomeData } from "@/lib/home-store";
import { transformHttpData, transformWsMessage } from "@/lib/home-transport";

describe("shared home data", () => {
  it("applies incremental values by id without discarding other readings", () => {
    const initial = createMockHomeSnapshot(0);
    const next = mergeHomeData(initial, {
      energy: { grid: { power: 825 } },
      temps: [{ id: "indoor", value: 23.6 }],
      water: { pumps: [{ id: "irrigation", on: true }] },
      loads: [{ id: "car", power: 0, state: "off" }],
    });

    expect(next.energy.grid.power).toBe(825);
    expect(next.energy.grid.exported).toBe(5.8);
    expect(next.temps.find((item) => item.id === "indoor")?.value).toBe(23.6);
    expect(next.temps.find((item) => item.id === "outdoor")?.value).toBe(initial.temps[1]?.value);
    expect(next.water.pumps.find((item) => item.id === "well")?.on).toBe(true);
    expect(next.water.pumps.find((item) => item.id === "irrigation")?.on).toBe(true);
    expect(next.loads.find((item) => item.id === "car")?.state).toBe("off");
    expect(next.loads.find((item) => item.id === "heater")?.power).toBe(initial.loads[1]?.power);
  });

  it("notifies store subscribers when a socket patch arrives", () => {
    const store = createHomeStore(createMockHomeSnapshot(0));
    const listener = vi.fn();
    const unsubscribe = store.subscribe(listener);

    store.applyPatch(createMockHomePatch(1));

    expect(listener).toHaveBeenCalledTimes(1);
    expect(store.getSnapshot().data.energy.solarEast.power).toBe(
      createMockHomeSnapshot(1).energy.solarEast.power,
    );
    unsubscribe();
  });

  it("validates both transport adapters and rejects out-of-range values", () => {
    expect(transformHttpData(createMockHomeSnapshot(0)).energy.battery.soc).toBe(72);
    expect(transformWsMessage({ energy: { grid: { power: -950 } } }).energy?.grid?.power).toBe(
      -950,
    );
    expect(() =>
      transformWsMessage({ water: { reservoirs: [{ id: "tank", pct: 140 }] } }),
    ).toThrow();
  });
});
