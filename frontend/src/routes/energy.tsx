import { createFileRoute } from "@tanstack/react-router";
import { BatteryCharging, Home, Sun, UtilityPole } from "lucide-react";
import { useState } from "react";
import { EnergyFlow } from "@/components/home/EnergyFlow";
import { HistoryChart } from "@/components/home/HistoryChart";
import { PageHeader } from "@/components/home/PageHeader";
import { SettingsDialog } from "@/components/home/SettingsDialog";
import {
  batteryTemperatureStatus,
  batteryTone,
  energyToneText,
  fmtW,
  useLiveHome,
} from "@/lib/home-data";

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
  solar: "Solar",
  grid: "Grid",
  battery: "Battery",
  home: "Home",
};

function Energy() {
  const { energy: e } = useLiveHome();
  const batteryColor = batteryTone(e.battery.power, e.battery.soc);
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
              id: "solar",
              label: labels["solar"]!,
              icon: Sun,
              tone: "solar",
              col: 2,
              row: 1,
              flow: e.solar.power,
              value: fmtW(e.solar.power),
              showFlowCaption: false,
              details: (
                <>
                  <div>Discarded {fmtW(e.solar.discarded)}</div>
                  <div>Today {kwh(e.solar.today)}</div>
                </>
              ),
              status: e.solar.status,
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
              flowLabel: (
                <span className={e.grid.power < 0 ? "text-primary" : "text-grid"}>
                  {e.grid.power < 0 ? "Exporting" : e.grid.power > 0 ? "Consuming" : "No grid flow"}
                </span>
              ),
              flowTone: e.grid.power < 0 ? "home" : "grid",
              details: (
                <>
                  <div>↓ Import {kwh(e.grid.imported)}</div>
                  <div>↑ Export {kwh(e.grid.exported)}</div>
                </>
              ),
            },
            {
              id: "battery",
              label: labels["battery"]!,
              icon: BatteryCharging,
              tone: batteryColor,
              col: 3,
              row: 2,
              flow: -e.battery.power,
              value: fmtW(e.battery.power),
              valueTone: batteryColor,
              showFlowCaption: false,
              details: (
                <>
                  <div className={energyToneText[batteryColor]}>
                    {e.battery.soc}% SoC · {e.battery.power > 0 ? "Charging" : "Discharging"}
                  </div>
                  <div>{e.battery.temp.toFixed(1)}°C</div>
                  <div>↓ Charged {kwh(e.battery.charged)}</div>
                  <div>↑ Discharged {kwh(e.battery.discharged)}</div>
                </>
              ),
              status: batteryTemperatureStatus(e.battery.temp),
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
