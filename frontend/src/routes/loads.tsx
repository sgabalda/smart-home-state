import { createFileRoute } from "@tanstack/react-router";
import { Car, Droplets, Flame, Heater } from "lucide-react";
import { useState } from "react";
import { HistoryChart } from "@/components/home/HistoryChart";
import { PageHeader } from "@/components/home/PageHeader";
import { SettingsDialog } from "@/components/home/SettingsDialog";
import { Tile } from "@/components/home/Tile";
import { fmtW, useLiveHome } from "@/lib/home-data";
import { cn } from "@/lib/utils";

export const Route = createFileRoute("/loads")({
  head: () => ({
    meta: [
      { title: "Automatic loads — Homeflow" },
      {
        name: "description",
        content: "Status, power and daily energy of every automatically managed load.",
      },
      { property: "og:title", content: "Automatic loads — Homeflow" },
      {
        property: "og:description",
        content: "Status, power and daily energy of every automatically managed load.",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Loads,
});

const icons = { car: Car, heater: Flame, stove: Heater, pool: Droplets } as Record<
  string,
  typeof Car
>;
const stateCls = {
  on: "bg-primary/15 text-primary",
  off: "bg-muted text-muted-foreground",
  disabled: "bg-destructive/15 text-destructive",
};

function Loads() {
  const { loads } = useLiveHome();
  const [sel, setSel] = useState<string | null>(null);
  const [open, setOpen] = useState(false);
  const selItem = loads.find((l) => l.id === sel);

  return (
    <>
      <PageHeader title="Automatic loads" hint="Select a device to see its history and settings" />
      <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
        {loads.map((l) => {
          const Icon = icons[l.id] ?? Car;
          return (
            <Tile
              key={l.id}
              label={l.label}
              status={l.status}
              selected={sel === l.id}
              onSelect={() => setSel((s) => (s === l.id ? null : l.id))}
              onSettings={() => setOpen(true)}
              className={cn(l.state === "disabled" && "opacity-70")}
            >
              <div className="flex items-center justify-between gap-2">
                <Icon
                  className={cn(
                    "size-6",
                    l.state === "on" ? "text-primary" : "text-muted-foreground",
                  )}
                />
                <span
                  className={cn(
                    "rounded-full px-2.5 py-0.5 text-xs font-semibold uppercase",
                    stateCls[l.state],
                  )}
                >
                  {l.state}
                </span>
              </div>
              <div className="mt-3 font-display font-semibold">{l.label}</div>
              <div className="mt-1 font-mono text-2xl font-semibold tabular-nums">
                {fmtW(l.power)}
              </div>
              <div className="font-mono text-xs text-muted-foreground">
                Today {l.today.toFixed(1)} kWh
              </div>
            </Tile>
          );
        })}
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
