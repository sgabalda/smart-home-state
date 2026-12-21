import { createFileRoute, Link } from "@tanstack/react-router";
import {
  BatteryCharging,
  Droplets,
  Home,
  Thermometer,
  UtilityPole,
  Sun,
  Car,
  Flame,
  Heater,
} from "lucide-react";
import { EnergyFlow } from "@/components/home/EnergyFlow";
import { PageHeader } from "@/components/home/PageHeader";
import { TankGauge } from "@/components/home/TankGauge";
import { Tile } from "@/components/home/Tile";
import {
  batteryTemperatureStatus,
  batteryTone,
  energyToneText,
  fmtW,
  useLiveHome,
} from "@/lib/home-data";
import { cn } from "@/lib/utils";

export const Route = createFileRoute("/")({
  head: () => ({
    meta: [
      { title: "Overview — Homeflow" },
      {
        name: "description",
        content: "Live overview of energy, temperatures, water and automatic loads.",
      },
      { property: "og:title", content: "Overview — Homeflow" },
      {
        property: "og:description",
        content: "Live overview of energy, temperatures, water and automatic loads.",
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
  to?: "/energy" | "/water" | "/loads";
  children: React.ReactNode;
}) {
  return (
    <section className="rounded-2xl border bg-surface p-5">
      <div className="mb-4 flex items-center justify-between">
        <h2 className="font-display text-lg font-semibold">{title}</h2>
        {to && (
          <Link to={to} className="text-xs font-medium text-primary hover:underline">
            Details →
          </Link>
        )}
      </div>
      {children}
    </section>
  );
}

function Overview() {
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
      <PageHeader title="Overview" hint="Live readings from around the house" />
      <div className="grid gap-5 lg:grid-cols-3">
        <div className="lg:col-span-2">
          <Section title="Energy flow" to="/energy">
            <EnergyFlow
              nodes={[
                {
                  id: "solar",
                  label: "Solar",
                  icon: Sun,
                  tone: "solar",
                  col: 2,
                  row: 1,
                  flow: solar,
                  value: fmtW(solar),
                  details: <>Discarded {fmtW(e.solar.discarded)}</>,
                  status: e.solar.status,
                },
                {
                  id: "grid",
                  label: "Grid",
                  icon: UtilityPole,
                  tone: "grid",
                  col: 1,
                  row: 2,
                  flow: e.grid.power,
                  value: fmtW(e.grid.power),
                  flowLabel: (
                    <span className={e.grid.power < 0 ? "text-primary" : "text-grid"}>
                      {e.grid.power < 0
                        ? "Exporting"
                        : e.grid.power > 0
                          ? "Consuming"
                          : "No grid flow"}
                    </span>
                  ),
                  flowTone: e.grid.power < 0 ? "home" : "grid",
                },
                {
                  id: "battery",
                  label: "Battery",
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
                        {e.battery.soc}% SoC · {e.battery.power > 0 ? "Charging" : "Discharging"}
                      </div>
                      <div>{e.battery.temp.toFixed(1)}°C</div>
                    </>
                  ),
                  status: batteryTemperatureStatus(e.battery.temp),
                },
              ]}
              home={{
                id: "home",
                label: "Home",
                icon: Home,
                tone: "home",
                value: fmtW(e.home.power),
                status: e.home.status,
              }}
            />
          </Section>
        </div>
        <Section title="Temperatures">
          <div className="grid gap-3">
            {d.temps.map((t) => (
              <Tile key={t.id} label={t.label} status={t.status}>
                <div className="flex items-center justify-between">
                  <span className="flex items-center gap-2 text-sm text-muted-foreground">
                    <Thermometer className="size-4 text-solar" />
                    {t.label}
                  </span>
                  <span className="mr-4 font-mono text-2xl font-semibold tabular-nums">
                    {t.value.toFixed(1)}°C
                  </span>
                </div>
              </Tile>
            ))}
          </div>
        </Section>
        <Section title="Water storage" to="/water">
          <div className="flex gap-5">
            <TankGauge pct={waterPct} className="h-44 w-24 shrink-0" />
            <div className="flex min-w-0 flex-col justify-between">
              <div>
                <div className="font-mono text-4xl font-semibold tabular-nums">{waterPct}%</div>
                <div className="font-mono text-sm text-muted-foreground">
                  {Math.round(stored).toLocaleString("en")} / {cap.toLocaleString("en")} L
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
                    {p.label} <span className="text-muted-foreground">{p.on ? "on" : "off"}</span>
                  </li>
                ))}
              </ul>
              {!anyPump && <p className="text-xs text-muted-foreground">All pumps idle</p>}
            </div>
          </div>
        </Section>
        <div className="lg:col-span-2">
          <Section title="Automatic loads" to="/loads">
            <div className="grid gap-3 sm:grid-cols-3">
              {enabled.map((l) => {
                const Icon = loadIcons[l.id] ?? Car;
                return (
                  <Tile key={l.id} label={l.label} status={l.status}>
                    <div className="flex items-center gap-2">
                      <Icon
                        className={cn(
                          "size-5",
                          l.state === "on" ? "text-primary" : "text-muted-foreground",
                        )}
                      />
                      <span className="truncate text-sm font-medium">{l.label}</span>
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
                        {l.state}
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
