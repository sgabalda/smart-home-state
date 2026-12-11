import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { HistoryChart } from "@/components/home/HistoryChart";
import { PageHeader } from "@/components/home/PageHeader";
import { SettingsDialog } from "@/components/home/SettingsDialog";
import { TankGauge } from "@/components/home/TankGauge";
import { Tile } from "@/components/home/Tile";
import { useLiveHome } from "@/lib/home-data";

export const Route = createFileRoute("/water")({
  head: () => ({
    meta: [
      { title: "Water storage — Homeflow" },
      { name: "description", content: "Water level and stored liters in the tank and pond." },
      { property: "og:title", content: "Water storage — Homeflow" },
      {
        property: "og:description",
        content: "Water level and stored liters in the tank and pond.",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Water,
});

function Water() {
  const { water } = useLiveHome();
  const [sel, setSel] = useState<string | null>(null);
  const [open, setOpen] = useState(false);
  const selItem = water.reservoirs.find((r) => r.id === sel);

  return (
    <>
      <PageHeader title="Water storage" hint="Select a reservoir to see its history and settings" />
      <div className="grid gap-5 sm:grid-cols-2">
        {water.reservoirs.map((r) => (
          <Tile
            key={r.id}
            label={r.label}
            status={r.status}
            selected={sel === r.id}
            onSelect={() => setSel((s) => (s === r.id ? null : r.id))}
            onSettings={() => setOpen(true)}
          >
            <div className="flex gap-5">
              <TankGauge pct={r.pct} className="h-36 w-20 shrink-0" />
              <div className="min-w-0 space-y-2">
                <div className="font-display text-lg font-semibold">{r.label}</div>
                <div className="font-mono text-4xl font-semibold tabular-nums text-water">
                  {r.pct}%
                </div>
                <div className="font-mono text-sm text-muted-foreground">
                  <div>Level {((r.height * r.pct) / 100).toFixed(2)} m</div>
                  <div>
                    {Math.round((r.capacity * r.pct) / 100).toLocaleString("en")} L of{" "}
                    {r.capacity.toLocaleString("en")} L
                  </div>
                </div>
              </div>
            </div>
          </Tile>
        ))}
      </div>
      {sel && (
        <div className="mt-5">
          <HistoryChart key={sel} id={sel} />
        </div>
      )}
      <SettingsDialog id={sel} title={selItem?.label ?? ""} open={open} onOpenChange={setOpen} />
    </>
  );
}
