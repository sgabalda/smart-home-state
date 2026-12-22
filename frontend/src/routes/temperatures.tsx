import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { HistoryChart } from "@/components/home/HistoryChart";
import { PageHeader } from "@/components/home/PageHeader";
import { SettingsDialog } from "@/components/home/SettingsDialog";
import { TemperatureReading } from "@/components/home/TemperatureReading";
import { Tile } from "@/components/home/Tile";
import { useLiveHome } from "@/lib/home-data";

export const Route = createFileRoute("/temperatures")({
  head: () => ({
    meta: [
      { title: "Temperatures — Homeflow" },
      {
        name: "description",
        content: "Temperature readings and controller status around the house.",
      },
      { property: "og:title", content: "Temperatures — Homeflow" },
      {
        property: "og:description",
        content: "Temperature readings and controller status around the house.",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Temperatures,
});

function Temperatures() {
  const { temps } = useLiveHome();
  const [selected, setSelected] = useState<string | null>(null);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const selectedTemperature = temps.find((temperature) => temperature.id === selected);

  return (
    <>
      <PageHeader
        title="Temperatures"
        hint="Select a reading to see its history; configurable devices also have settings"
      />
      <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
        {temps.map((temperature) => (
          <Tile
            key={temperature.id}
            label={temperature.label}
            status={temperature.status}
            selected={selected === temperature.id}
            onSelect={() =>
              setSelected((current) => (current === temperature.id ? null : temperature.id))
            }
            onSettings={
              temperature.id === "outdoor" || temperature.id === "battery-temperature"
                ? undefined
                : () => setSettingsOpen(true)
            }
          >
            <TemperatureReading temperature={temperature} />
          </Tile>
        ))}
      </div>
      {selected && (
        <div className="mt-5">
          <HistoryChart key={selected} id={selected} />
        </div>
      )}
      <SettingsDialog
        id={selected}
        title={selectedTemperature?.label ?? ""}
        open={settingsOpen}
        onOpenChange={setSettingsOpen}
      />
    </>
  );
}
