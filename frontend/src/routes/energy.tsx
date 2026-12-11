import { createFileRoute } from "@tanstack/react-router";
import { BatteryCharging, Home, Sun, UtilityPole } from "lucide-react";
import { useState } from "react";
import { EnergyFlow } from "@/components/home/EnergyFlow";
import { HistoryChart } from "@/components/home/HistoryChart";
import { PageHeader } from "@/components/home/PageHeader";
import { SettingsDialog } from "@/components/home/SettingsDialog";
import { fmtW, useLiveHome } from "@/lib/home-data";

export const Route = createFileRoute("/energy")({
  head: () => ({
    meta: [
      { title: "Energy — Homeflow" },
      {
        name: "description",
        content: "Detailed energy flow between solar, grid, battery and home.",
      },
      { property: "og:title", content: "Energy — Homeflow" },
      {
        property: "og:description",
        content: "Detailed energy flow between solar, grid, battery and home.",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Energy,
});

const labels: Record<string, string> = {
  solarEast: "Solar east",
  solarWest: "Solar west",
  grid: "Grid",
  battery: "Battery",
  home: "Home",
};

function Energy() {
  const { energy: e } = useLiveHome();
  const [sel, setSel] = useState<string | null>(null);
  const [open, setOpen] = useState(false);
  const kwh = (v: number) => `${v.toFixed(1)} kWh`;

  return (
    <>
      <PageHeader title="Energy" hint="Select an item to see its history and settings" />
      <div className="rounded-2xl border bg-surface p-5">
        <EnergyFlow
          selected={sel}
          onSelect={(id) => setSel((s) => (s === id ? null : id))}
          onSettings={() => setOpen(true)}
          nodes={[
            {
              id: "solarEast",
              label: labels["solarEast"]!,
              icon: Sun,
              tone: "solar",
              col: 1,
              row: 1,
              flow: e.solarEast.power,
              value: fmtW(e.solarEast.power),
              details: <>Today {kwh(e.solarEast.today)}</>,
              status: e.solarEast.status,
            },
            {
              id: "solarWest",
              label: labels["solarWest"]!,
              icon: Sun,
              tone: "solar",
              col: 3,
              row: 1,
              flow: e.solarWest.power,
              value: fmtW(e.solarWest.power),
              details: <>Today {kwh(e.solarWest.today)}</>,
              status: e.solarWest.status,
            },
            {
              id: "grid",
              label: labels["grid"]!,
              icon: UtilityPole,
              tone: "grid",
              col: 1,
              row: 2,
              flow: e.grid.power,
              value: fmtW(e.grid.power),
              details: (
                <>
                  <div>↓ Import {kwh(e.grid.imported)}</div>
                  <div>↑ Export {kwh(e.grid.exported)}</div>
                </>
              ),
              status: e.grid.status,
            },
            {
              id: "battery",
              label: labels["battery"]!,
              icon: BatteryCharging,
              tone: "battery",
              col: 3,
              row: 2,
              flow: e.battery.power,
              value: fmtW(e.battery.power),
              details: (
                <>
                  <div className="text-battery">
                    {e.battery.soc}% SoC · {e.battery.temp.toFixed(1)}°C
                  </div>
                  <div>↓ Charged {kwh(e.battery.charged)}</div>
                  <div>↑ Discharged {kwh(e.battery.discharged)}</div>
                </>
              ),
              status: e.battery.status,
            },
          ]}
          home={{
            id: "home",
            label: labels["home"]!,
            icon: Home,
            tone: "home",
            value: fmtW(e.home.power),
            details: <>Today {kwh(e.home.today)}</>,
            status: e.home.status,
          }}
        />
      </div>
      {sel && (
        <div className="mt-5">
          <HistoryChart key={sel} id={sel} />
        </div>
      )}
      <SettingsDialog
        id={sel}
        title={sel ? (labels[sel] ?? "") : ""}
        open={open}
        onOpenChange={setOpen}
      />
    </>
  );
}
