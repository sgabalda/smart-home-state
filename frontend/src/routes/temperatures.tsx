import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { HistoryChart } from "@/components/home/HistoryChart";
import { PageHeader } from "@/components/home/PageHeader";
import { SettingsDialog } from "@/components/home/SettingsDialog";
import { TemperatureReading } from "@/components/home/TemperatureReading";
import { Tile } from "@/components/home/Tile";
import { useLiveHome } from "@/lib/home-data";
import { getMessage, useI18n } from "@/lib/i18n";

export const Route = createFileRoute("/temperatures")({
  head: () => ({
    meta: [
      { title: `${getMessage("en", "temperatures")} — ${getMessage("en", "appName")}` },
      {
        name: "description",
        content: getMessage("en", "temperaturesDescription"),
      },
      {
        property: "og:title",
        content: `${getMessage("en", "temperatures")} — ${getMessage("en", "appName")}`,
      },
      {
        property: "og:description",
        content: getMessage("en", "temperaturesDescription"),
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Temperatures,
});

function Temperatures() {
  const { t, itemLabel } = useI18n();
  const { temps } = useLiveHome();
  const [selected, setSelected] = useState<string | null>(null);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const selectedTemperature = temps.find((temperature) => temperature.id === selected);

  return (
    <>
      <PageHeader title={t("temperatures")} hint={t("temperaturesHint")} />
      <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
        {temps.map((temperature) => (
          <Tile
            key={temperature.id}
            label={itemLabel(temperature.id, temperature.label)}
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
        title={
          selectedTemperature ? itemLabel(selectedTemperature.id, selectedTemperature.label) : ""
        }
        open={settingsOpen}
        onOpenChange={setSettingsOpen}
      />
    </>
  );
}
