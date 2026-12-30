import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { toast } from "sonner";
import { BatteriesClosetSettingsDialog } from "@/components/home/BatteriesClosetSettingsDialog";

vi.mock("sonner", () => ({ toast: { success: vi.fn() } }));

const settings = {
  revision: { startedAt: "2026-12-27T00:00:00Z", sequence: 3 },
  goalBatteriesClosetTemperature: 21,
  fanMode: "automatic",
};

const range = {
  start: 10,
  end: 35,
};

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("batteries closet settings dialog", () => {
  it("closes and confirms when settings are saved with an empty 204 response", async () => {
    const onOpenChange = vi.fn();
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(new Response(JSON.stringify(settings), { status: 200 }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }));
    vi.stubGlobal("fetch", fetchMock);

    render(
      <BatteriesClosetSettingsDialog title="Batteries closet" open onOpenChange={onOpenChange} />,
    );

    const temperature = await screen.findByRole("spinbutton");
    expect(temperature).toHaveValue(21);
    fireEvent.change(temperature, { target: { value: "22" } });
    fireEvent.click(screen.getByRole("button", { name: "Desa" }));

    await waitFor(() => expect(onOpenChange).toHaveBeenCalledWith(false));
    expect(toast.success).toHaveBeenCalledWith("S'ha desat la configuració (Batteries closet)");
    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "/api/forms/batteries-closet",
      expect.objectContaining({
        method: "PUT",
        body: JSON.stringify({
          ...settings,
          goalBatteriesClosetTemperature: 22,
        }),
      }),
    );
  });

  it("keeps the edited settings when the service responds with 503", async () => {
    const onOpenChange = vi.fn();
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(new Response(JSON.stringify(settings), { status: 200 }))
      .mockResolvedValueOnce(new Response("Unavailable", { status: 503 }));
    vi.stubGlobal("fetch", fetchMock);

    render(
      <BatteriesClosetSettingsDialog title="Batteries closet" open onOpenChange={onOpenChange} />,
    );

    const temperature = await screen.findByRole("spinbutton");
    fireEvent.change(temperature, { target: { value: "22" } });
    fireEvent.click(screen.getByRole("button", { name: "Desa" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "No s'ha pogut desar la configuració ara mateix. Torna-ho a provar d'aquí a uns moments.",
    );
    expect(temperature).toHaveValue(22);
    expect(onOpenChange).not.toHaveBeenCalledWith(false);
  });

  it("keeps the edited settings when the service responds with 422", async () => {
    const onOpenChange = vi.fn();
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(new Response(JSON.stringify(settings), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify(range), { status: 422 }));
    vi.stubGlobal("fetch", fetchMock);

    render(
      <BatteriesClosetSettingsDialog title="Batteries closet" open onOpenChange={onOpenChange} />,
    );

    const temperature = await screen.findByRole("spinbutton");
    fireEvent.change(temperature, { target: { value: "44" } });
    fireEvent.click(screen.getByRole("button", { name: "Desa" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "El valor ha d'estar en el rang 10 - 35",
    );
    expect(temperature).toHaveValue(44);
    expect(onOpenChange).not.toHaveBeenCalledWith(false);
  });

  it("shows a conflict and updates settings from the 409 response body", async () => {
    const latest = {
      revision: { startedAt: settings.revision.startedAt, sequence: 4 },
      goalBatteriesClosetTemperature: 24,
      fanMode: "off",
    };
    const onOpenChange = vi.fn();
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(new Response(JSON.stringify(settings), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify(latest), { status: 409 }));
    vi.stubGlobal("fetch", fetchMock);

    render(
      <BatteriesClosetSettingsDialog title="Batteries closet" open onOpenChange={onOpenChange} />,
    );

    const temperature = await screen.findByRole("spinbutton");
    fireEvent.change(temperature, { target: { value: "22" } });
    fireEvent.click(screen.getByRole("button", { name: "Desa" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("La configuració ha canviat.");
    expect(temperature).toHaveValue(24);
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(onOpenChange).not.toHaveBeenCalledWith(false);
  });
});
