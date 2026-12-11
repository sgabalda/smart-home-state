import { act, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { HomeProvider } from "@/components/home/HomeProvider";
import { useHomeData } from "@/lib/home-store";
import { createMockHomeSnapshot } from "@/lib/home-mock";
import type { HomeBootstrap, HomeDataPatch } from "@/lib/home-types";

const mocks = vi.hoisted(() => ({ load: vi.fn(), connect: vi.fn() }));
vi.mock("@/lib/home-api", () => ({ loadHomeSnapshot: mocks.load }));
vi.mock("@/lib/home-socket", () => ({ connectHomeSocket: mocks.connect }));

function Reading() {
  return <output aria-label="Grid power">{useHomeData().energy.grid.power}</output>;
}

afterEach(() => vi.resetAllMocks());

describe("browser shared home provider", () => {
  it("finishes HTTP bootstrap before accepting socket patches and cleans up on unmount", async () => {
    let resolveBootstrap: ((value: HomeBootstrap) => void) | undefined;
    mocks.load.mockImplementation(
      () =>
        new Promise<HomeBootstrap>((resolve) => {
          resolveBootstrap = resolve;
        }),
    );
    let onPatch: ((patch: HomeDataPatch) => void) | undefined;
    const disconnect = vi.fn();
    mocks.connect.mockImplementation((callbacks: { onPatch: (patch: HomeDataPatch) => void }) => {
      onPatch = callbacks.onPatch;
      return disconnect;
    });
    const view = render(
      <HomeProvider>
        <Reading />
      </HomeProvider>,
    );
    expect(mocks.connect).not.toHaveBeenCalled();
    const snapshot = createMockHomeSnapshot(0);
    snapshot.energy.grid.power = 825;
    await act(async () => resolveBootstrap?.({ snapshot, source: "http" }));
    await waitFor(() => expect(screen.getByLabelText("Grid power")).toHaveTextContent("825"));
    expect(mocks.connect).toHaveBeenCalledTimes(1);
    act(() => onPatch?.({ energy: { grid: { power: 900 } } }));
    expect(screen.getByLabelText("Grid power")).toHaveTextContent("900");
    view.unmount();
    expect(disconnect).toHaveBeenCalledTimes(1);
    const signal: unknown = mocks.load.mock.calls[0]?.[0];
    expect(signal).toBeInstanceOf(AbortSignal);
    if (!(signal instanceof AbortSignal)) throw new Error("Missing abort signal");
    expect(signal.aborted).toBe(true);
  });

  it("does not open a socket after unmounting while HTTP is pending", async () => {
    let resolveBootstrap: ((value: HomeBootstrap) => void) | undefined;
    mocks.load.mockImplementation(
      () =>
        new Promise<HomeBootstrap>((resolve) => {
          resolveBootstrap = resolve;
        }),
    );
    const view = render(
      <HomeProvider>
        <Reading />
      </HomeProvider>,
    );
    view.unmount();
    await act(async () =>
      resolveBootstrap?.({ snapshot: createMockHomeSnapshot(0), source: "mock" }),
    );
    expect(mocks.connect).not.toHaveBeenCalled();
  });
});
