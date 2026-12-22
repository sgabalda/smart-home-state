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
import { getMessage, useI18n } from "@/lib/i18n";

export const Route = createFileRoute("/energy")({
  head: () => ({
    meta: [
      { title: `${getMessage("en", "navEnergy")} — ${getMessage("en", "appName")}` },
      {
        name: "description",
        content: getMessage("en", "energyDescription"),
      },
      {
        property: "og:title",
        content: `${getMessage("en", "navEnergy")} — ${getMessage("en", "appName")}`,
      },
      {
        property: "og:description",
        content: getMessage("en", "energyDescription"),
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Energy,
});

const labels = {
  solar: "solar",
  grid: "grid",
  battery: "battery",
  home: "home",
} as const;

function Energy() {
  const { t } = useI18n();
  const { energy: e } = useLiveHome();
  const batteryColor = batteryTone(e.battery.power, e.battery.soc);
  const [sel, setSel] = useState<string | null>(null);
  const [open, setOpen] = useState(false);
  const kwh = (v: number) => `${v.toFixed(1)} kWh`;
  const selectedLabel = sel ? labels[sel as keyof typeof labels] : undefined;

  return (
    <>
      <PageHeader title={t("navEnergy")} hint={t("energyHint")} />
      <div className="rounded-2xl border bg-surface p-5">
        <EnergyFlow
          selected={sel}
          onSelect={(id) => setSel((s) => (s === id ? null : id))}
          onSettings={() => setOpen(true)}
          nodes={[
            {
              id: "solar",
              label: t("solar"),
              icon: Sun,
              tone: "solar",
              col: 2,
              row: 1,
              flow: e.solar.power,
              value: fmtW(e.solar.power),
              showFlowCaption: false,
              details: (
                <>
                  <div>
                    {t("discarded")} {fmtW(e.solar.discarded)}
                  </div>
                  <div>
                    {t("today")} {kwh(e.solar.today)}
                  </div>
                </>
              ),
              status: e.solar.status,
            },
            {
              id: "grid",
              label: t("grid"),
              icon: UtilityPole,
              tone: "grid",
              col: 1,
              row: 2,
              flow: e.grid.power,
              value: fmtW(e.grid.power),
              flowLabel: (
                <span className={e.grid.power < 0 ? "text-primary" : "text-grid"}>
                  {e.grid.power < 0
                    ? t("exporting")
                    : e.grid.power > 0
                      ? t("consuming")
                      : t("noGridFlow")}
                </span>
              ),
              flowTone: e.grid.power < 0 ? "home" : "grid",
              details: (
                <>
                  <div>
                    ↓ {t("import")} {kwh(e.grid.imported)}
                  </div>
                  <div>
                    ↑ {t("export")} {kwh(e.grid.exported)}
                  </div>
                </>
              ),
            },
            {
              id: "battery",
              label: t("battery"),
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
                    {e.battery.soc}% SoC · {e.battery.power > 0 ? t("charging") : t("discharging")}
                  </div>
                  <div>{e.battery.temp.toFixed(1)}°C</div>
                  <div>
                    ↓ {t("charging")} {kwh(e.battery.charged)}
                  </div>
                  <div>
                    ↑ {t("discharging")} {kwh(e.battery.discharged)}
                  </div>
                </>
              ),
              status: batteryTemperatureStatus(e.battery.temp),
            },
          ]}
          home={{
            id: "home",
            label: t("home"),
            icon: Home,
            tone: "home",
            value: fmtW(e.home.power),
            details: (
              <>
                {t("today")} {kwh(e.home.today)}
              </>
            ),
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
        title={selectedLabel ? t(selectedLabel) : ""}
        open={open}
        onOpenChange={setOpen}
      />
    </>
  );
}
