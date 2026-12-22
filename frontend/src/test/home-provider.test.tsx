import { act, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { HomeProvider } from "@/components/home/HomeProvider";
import { createMockHomeSnapshot } from "@/lib/home-mock";
import { useHomeData, useSystemStatus } from "@/lib/home-store";
import type { ServerMessage } from "@/generated/api-types";
import type { HomeDataPatch } from "@/lib/home-types";

const mocks = vi.hoisted(() => ({ connect: vi.fn() }));
vi.mock("@/lib/home-socket", () => ({ connectHomeSocket: mocks.connect }));

function Reading() {
  const gridPower = useHomeData().energy.grid.power;
  const solarPower = useHomeData().energy.solar.power;
  const systemStatus = useSystemStatus();
  return (
    <>
      <output aria-label="Grid power">{gridPower}</output>
      <output aria-label="Solar power">{solarPower}</output>
      <output aria-label="Solar watts">{systemStatus?.energy.solarWatts ?? "pending"}</output>
    </>
  );
}

afterEach(() => vi.resetAllMocks());

describe("browser shared home provider", () => {
  it("connects directly and applies server messages without replacing mock-only domains", async () => {
    let onPatch: ((patch: HomeDataPatch) => void) | undefined;
    let onMessage: ((message: ServerMessage) => void) | undefined;
    const disconnect = vi.fn();
    mocks.connect.mockImplementation(
      (callbacks: {
        onPatch: (patch: HomeDataPatch) => void;
        onMessage: (message: ServerMessage) => void;
      }) => {
        onPatch = callbacks.onPatch;
        onMessage = callbacks.onMessage;
        return disconnect;
      },
    );
    const view = render(
      <HomeProvider>
        <Reading />
      </HomeProvider>,
    );
    await waitFor(() => expect(mocks.connect).toHaveBeenCalledTimes(1));
    expect(screen.getByLabelText("Grid power")).toHaveTextContent(
      String(createMockHomeSnapshot(0).energy.grid.power),
    );
    expect(screen.getByLabelText("Solar watts")).toHaveTextContent("pending");
    const mockSolarPower = screen.getByLabelText("Solar power").textContent;
    act(() =>
      onMessage?.({
        type: "snapshot",
        data: {
          energy: {
            solarWatts: 1800,
            solarDiscardedWatts: 60,
            gridWatts: -250,
            homeConsumptionWatts: 2200,
            batteryWatts: -300,
            batterySoc: 71,
          },
          temperatures: {
            batteryCelsius: 25,
            outdoorCelsius: 10,
            batteriesClosetCelsius: 25,
            electronicsClosetCelsius: 28,
            waterHeaterCelsius: 51,
            batteryFanOn: false,
            batteryFanSynchronized: true,
            electronicsFanOn: false,
            electronicsFanSynchronized: true,
            temperatureControllerOffline: false,
            heaterHot: false,
            heaterControllerOffline: false,
          },
        },
      }),
    );
    expect(screen.getByLabelText("Solar watts")).toHaveTextContent("1800");
    expect(screen.getByLabelText("Solar power")).toHaveTextContent("1800");
    expect(screen.getByLabelText("Grid power")).toHaveTextContent("-250");
    expect(screen.getByLabelText("Solar power").textContent).not.toBe(mockSolarPower);
    expect(mocks.connect).toHaveBeenCalledTimes(1);
    act(() => onPatch?.({ energy: { grid: { power: 900 } } }));
    expect(screen.getByLabelText("Grid power")).toHaveTextContent("900");
    view.unmount();
    expect(disconnect).toHaveBeenCalledTimes(1);
  });

  it("cleans up the socket connection when the provider unmounts", async () => {
    const disconnect = vi.fn();
    mocks.connect.mockReturnValue(disconnect);
    const view = render(
      <HomeProvider>
        <></>
      </HomeProvider>,
    );
    await waitFor(() => expect(mocks.connect).toHaveBeenCalledTimes(1));
    view.unmount();
    expect(disconnect).toHaveBeenCalledTimes(1);
  });
});
