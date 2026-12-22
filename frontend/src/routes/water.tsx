import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { HistoryChart } from "@/components/home/HistoryChart";
import { PageHeader } from "@/components/home/PageHeader";
import { SettingsDialog } from "@/components/home/SettingsDialog";
import { TankGauge } from "@/components/home/TankGauge";
import { Tile } from "@/components/home/Tile";
import { useLiveHome } from "@/lib/home-data";
import { getMessage, useI18n } from "@/lib/i18n";

export const Route = createFileRoute("/water")({
  head: () => ({
    meta: [
      { title: `${getMessage("en", "waterStorage")} — ${getMessage("en", "appName")}` },
      { name: "description", content: getMessage("en", "waterDescription") },
      {
        property: "og:title",
        content: `${getMessage("en", "waterStorage")} — ${getMessage("en", "appName")}`,
      },
      {
        property: "og:description",
        content: getMessage("en", "waterDescription"),
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Water,
});

function Water() {
  const { t, itemLabel, locale } = useI18n();
  const { water } = useLiveHome();
  const [sel, setSel] = useState<string | null>(null);
  const [open, setOpen] = useState(false);
  const selItem = water.reservoirs.find((r) => r.id === sel);

  return (
    <>
      <PageHeader title={t("waterStorage")} hint={t("waterHint")} />
      <div className="grid gap-5 sm:grid-cols-2">
        {water.reservoirs.map((r) => (
          <Tile
            key={r.id}
            label={itemLabel(r.id, r.label)}
            status={r.status}
            selected={sel === r.id}
            onSelect={() => setSel((s) => (s === r.id ? null : r.id))}
            onSettings={() => setOpen(true)}
          >
            <div className="flex gap-5">
              <TankGauge pct={r.pct} className="h-36 w-20 shrink-0" />
              <div className="min-w-0 space-y-2">
                <div className="font-display text-lg font-semibold">{itemLabel(r.id, r.label)}</div>
                <div className="font-mono text-4xl font-semibold tabular-nums text-water">
                  {r.pct}%
                </div>
                <div className="font-mono text-sm text-muted-foreground">
                  <div>
                    {t("level")} {((r.height * r.pct) / 100).toFixed(2)} m
                  </div>
                  <div>
                    {Math.round((r.capacity * r.pct) / 100).toLocaleString(locale)} L {t("of")}{" "}
                    {r.capacity.toLocaleString(locale)} L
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
      <SettingsDialog
        id={sel}
        title={selItem ? itemLabel(selItem.id, selItem.label) : ""}
        open={open}
        onOpenChange={setOpen}
      />
    </>
  );
}
