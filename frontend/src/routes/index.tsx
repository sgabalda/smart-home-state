import { createFileRoute, Link } from "@tanstack/react-router";
import {
  BatteryCharging,
  Droplets,
  Home,
  UtilityPole,
  Sun,
  Car,
  Flame,
  Heater,
} from "lucide-react";
import { EnergyFlow } from "@/components/home/EnergyFlow";
import { PageHeader } from "@/components/home/PageHeader";
import { TankGauge } from "@/components/home/TankGauge";
import { TemperatureReading } from "@/components/home/TemperatureReading";
import { Tile } from "@/components/home/Tile";
import {
  batteryTemperatureStatus,
  batteryTone,
  energyToneText,
  fmtW,
  useLiveHome,
} from "@/lib/home-data";
import { cn } from "@/lib/utils";
import { getMessage, useI18n } from "@/lib/i18n";

export const Route = createFileRoute("/")({
  head: () => ({
    meta: [
      { title: `${getMessage("en", "navOverview")} — ${getMessage("en", "appName")}` },
      {
        name: "description",
        content: getMessage("en", "overviewDescription"),
      },
      {
        property: "og:title",
        content: `${getMessage("en", "navOverview")} — ${getMessage("en", "appName")}`,
      },
      {
        property: "og:description",
        content: getMessage("en", "overviewDescription"),
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Overview,
});

const loadIcons = { car: Car, heater: Flame, stove: Heater, pool: Droplets } as Record<
  string,
  typeof Car
>;

function Section({
  title,
  to,
  children,
}: {
  title: string;
  to?: "/energy" | "/water" | "/loads" | "/temperatures";
  children: React.ReactNode;
}) {
  const { t } = useI18n();
  return (
    <section className="rounded-2xl border bg-surface p-5">
      <div className="mb-4 flex items-center justify-between">
        <h2 className="font-display text-lg font-semibold">{title}</h2>
        {to && (
          <Link to={to} className="text-xs font-medium text-primary hover:underline">
            {t("details")}
          </Link>
        )}
      </div>
      {children}
    </section>
  );
}

function Overview() {
  const { t, itemLabel, locale } = useI18n();
  const d = useLiveHome();
  const e = d.energy;
  const solar = e.solar.power;
  const batteryColor = batteryTone(e.battery.power, e.battery.soc);
  const cap = d.water.reservoirs.reduce((s, r) => s + r.capacity, 0);
  const stored = d.water.reservoirs.reduce((s, r) => s + (r.capacity * r.pct) / 100, 0);
  const waterPct = Math.round((stored / cap) * 100);
  const anyPump = d.water.pumps.some((p) => p.on);
  const enabled = d.loads.filter((l) => l.state !== "disabled");

  return (
    <>
      <PageHeader title={t("navOverview")} hint={t("overviewHint")} />
      <div className="grid gap-5 lg:grid-cols-3">
        <div className="lg:col-span-2">
          <Section title={t("energyFlow")} to="/energy">
            <EnergyFlow
              nodes={[
                {
                  id: "solar",
                  label: t("solar"),
                  icon: Sun,
                  tone: "solar",
                  col: 2,
                  row: 1,
                  flow: solar,
                  value: fmtW(solar),
                  details: (
                    <>
                      {t("discarded")} {fmtW(e.solar.discarded)}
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
                  details: (
                    <>
                      <div className={energyToneText[batteryColor]}>
                        {e.battery.soc}% SoC ·{" "}
                        {e.battery.power > 0 ? t("charging") : t("discharging")}
                      </div>
                      <div>{e.battery.temp.toFixed(1)}°C</div>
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
                status: e.home.status,
              }}
            />
          </Section>
        </div>
        <Section title={t("temperatures")} to="/temperatures">
          <div className="grid gap-3">
            {d.temps.map((temp) => (
              <Tile key={temp.id} label={itemLabel(temp.id, temp.label)} status={temp.status}>
                <TemperatureReading temperature={temp} compact />
              </Tile>
            ))}
          </div>
        </Section>
        <Section title={t("waterStorage")} to="/water">
          <div className="flex gap-5">
            <TankGauge pct={waterPct} className="h-44 w-24 shrink-0" />
            <div className="flex min-w-0 flex-col justify-between">
              <div>
                <div className="font-mono text-4xl font-semibold tabular-nums">{waterPct}%</div>
                <div className="font-mono text-sm text-muted-foreground">
                  {Math.round(stored).toLocaleString(locale)} / {cap.toLocaleString(locale)} L
                </div>
              </div>
              <ul className="space-y-1.5">
                {d.water.pumps.map((p) => (
                  <li key={p.id} className="flex items-center gap-2 text-sm">
                    <span
                      className={cn(
                        "size-2.5 rounded-full",
                        p.on ? "bg-water shadow-glow animate-pulse" : "bg-muted-foreground/40",
                      )}
                    />
                    {itemLabel(p.id, p.label)}{" "}
                    <span className="text-muted-foreground">{p.on ? t("on") : t("off")}</span>
                  </li>
                ))}
              </ul>
              {!anyPump && <p className="text-xs text-muted-foreground">{t("allPumpsIdle")}</p>}
            </div>
          </div>
        </Section>
        <div className="lg:col-span-2">
          <Section title={t("automaticLoads")} to="/loads">
            <div className="grid gap-3 sm:grid-cols-3">
              {enabled.map((l) => {
                const Icon = loadIcons[l.id] ?? Car;
                return (
                  <Tile key={l.id} label={itemLabel(l.id, l.label)} status={l.status}>
                    <div className="flex items-center gap-2">
                      <Icon
                        className={cn(
                          "size-5",
                          l.state === "on" ? "text-primary" : "text-muted-foreground",
                        )}
                      />
                      <span className="truncate text-sm font-medium">
                        {itemLabel(l.id, l.label)}
                      </span>
                    </div>
                    <div className="mt-2 flex items-baseline justify-between pr-4">
                      <span className="font-mono text-xl font-semibold tabular-nums">
                        {fmtW(l.power)}
                      </span>
                      <span
                        className={cn(
                          "text-xs font-semibold uppercase",
                          l.state === "on" ? "text-primary" : "text-muted-foreground",
                        )}
                      >
                        {t(
                          l.state === "on"
                            ? "stateOn"
                            : l.state === "off"
                              ? "stateOff"
                              : "stateDisabled",
                        )}
                      </span>
                    </div>
                  </Tile>
                );
              })}
            </div>
          </Section>
        </div>
      </div>
    </>
  );
}
