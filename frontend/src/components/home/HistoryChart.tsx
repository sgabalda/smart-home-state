import { useState } from "react";
import {
  Area,
  AreaChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { chartMeta, series, type Period } from "@/lib/home-data";
import { useI18n, type MessageKey } from "@/lib/i18n";
import { cn } from "@/lib/utils";

const periods: { id: Period; label: MessageKey }[] = [
  { id: "24h", label: "period24Hours" },
  { id: "7d", label: "period7Days" },
  { id: "30d", label: "period30Days" },
];

export function HistoryChart({ id }: { id: string }) {
  const { t, language } = useI18n();
  const [period, setPeriod] = useState<Period>("24h");
  const m = chartMeta[id];
  if (!m) return null;
  const data = series(m.seed, period, m.base, m.amp, m.min, m.max, language);
  return (
    <section className="rounded-xl border bg-card p-4 shadow-panel">
      <div className="mb-4 grid grid-cols-[minmax(0,1fr)_auto] items-center gap-3">
        <h2 className="truncate font-display text-lg font-semibold">{t(m.title)}</h2>
        <div
          role="group"
          aria-label={t("period")}
          className="flex rounded-lg border bg-muted p-0.5"
        >
          {periods.map((p) => (
            <button
              key={p.id}
              type="button"
              aria-pressed={period === p.id}
              onClick={() => setPeriod(p.id)}
              className={cn(
                "rounded-md px-3 py-1 text-xs font-medium transition",
                period === p.id
                  ? "bg-primary text-primary-foreground"
                  : "text-muted-foreground hover:text-foreground",
              )}
            >
              {t(p.label)}
            </button>
          ))}
        </div>
      </div>
      <div className="h-64">
        <ResponsiveContainer width="100%" height="100%">
          <AreaChart data={data} margin={{ left: 0, right: 8, top: 4 }}>
            <defs>
              <linearGradient id={`g-${id}`} x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stopColor="var(--primary)" stopOpacity={0.45} />
                <stop offset="100%" stopColor="var(--primary)" stopOpacity={0} />
              </linearGradient>
            </defs>
            <CartesianGrid stroke="var(--border)" strokeDasharray="3 3" vertical={false} />
            <XAxis
              dataKey="label"
              stroke="var(--muted-foreground)"
              fontSize={11}
              tickLine={false}
              minTickGap={24}
            />
            <YAxis
              stroke="var(--muted-foreground)"
              fontSize={11}
              tickLine={false}
              width={48}
              unit={m.unit === "%" ? "%" : ""}
            />
            <Tooltip
              contentStyle={{
                background: "var(--popover)",
                border: "1px solid var(--border)",
                borderRadius: 8,
                color: "var(--popover-foreground)",
              }}
              formatter={(v: number) => [`${v} ${m.unit}`, t(m.title)]}
            />
            <Area
              type="monotone"
              dataKey="value"
              stroke="var(--primary)"
              strokeWidth={2}
              fill={`url(#g-${id})`}
            />
          </AreaChart>
        </ResponsiveContainer>
      </div>
    </section>
  );
}
