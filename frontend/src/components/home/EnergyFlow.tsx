import { ArrowDown, ArrowUp, type LucideIcon } from "lucide-react";
import type { CSSProperties, ReactNode } from "react";
import { fmtW, type EnergyTone, type Status } from "@/lib/home-data";
import { useI18n } from "@/lib/i18n";
import { cn } from "@/lib/utils";
import { Tile } from "./Tile";

export type FlowNode = {
  id: string;
  label: string;
  icon: LucideIcon;
  tone: EnergyTone;
  flowTone?: EnergyTone;
  col: 1 | 2 | 3;
  row: 1 | 2;
  /** Power flowing toward the home (W); negative flows away. */
  flow: number;
  value: ReactNode;
  valueTone?: EnergyTone;
  flowLabel?: ReactNode;
  showFlowCaption?: boolean;
  details?: ReactNode;
  status?: Status | undefined;
};

const toneText = {
  solar: "text-solar",
  grid: "text-grid",
  battery: "text-battery",
  home: "text-primary",
  info: "text-info",
  warning: "text-warning",
  destructive: "text-destructive",
};
const toneStroke = {
  solar: "stroke-solar",
  grid: "stroke-grid",
  battery: "stroke-battery",
  home: "stroke-primary",
  info: "stroke-info",
  warning: "stroke-warning",
  destructive: "stroke-destructive",
};
const pct = { 1: "16.6%", 2: "50%", 3: "83.3%" } as const;
const rowPct = { 1: "25%", 2: "75%" } as const;

export function EnergyFlow({
  nodes,
  home,
  selected,
  onSelect,
  onSettings,
}: {
  nodes: FlowNode[];
  home: Omit<FlowNode, "col" | "row" | "flow">;
  selected?: string | null;
  onSelect?: (id: string) => void;
  onSettings?: (id: string) => void;
}) {
  const { t } = useI18n();
  const all: FlowNode[] = [...nodes, { ...home, col: 2, row: 2, flow: 0 }];
  return (
    <div className="relative grid auto-rows-fr grid-cols-1 gap-y-4 pl-12 sm:grid-cols-3 sm:grid-rows-[1fr_1fr] sm:gap-x-16 sm:gap-y-14 sm:pl-0">
      <svg
        className="pointer-events-none absolute inset-y-0 left-0 h-full w-12 overflow-visible sm:hidden"
        viewBox={`0 0 48 ${all.length * 100}`}
        preserveAspectRatio="none"
        aria-hidden="true"
      >
        {nodes.map((n, i) => {
          const active = Math.abs(n.flow) > 10;
          const lane = 6 + i * 8;
          const flowTone = n.flowTone ?? n.tone;
          return (
            <path
              key={n.id}
              d={`M 48 ${i * 100 + 50} H ${lane} V ${all.length * 100 - 50} H 48`}
              fill="none"
              strokeWidth={2}
              strokeLinecap="round"
              strokeLinejoin="round"
              vectorEffect="non-scaling-stroke"
              className={cn(
                active ? toneStroke[flowTone] : "stroke-border",
                active && "flow-line",
                n.flow < 0 && "flow-reverse",
              )}
            />
          );
        })}
      </svg>
      <svg
        className="pointer-events-none absolute inset-0 hidden h-full w-full sm:block"
        aria-hidden="true"
      >
        {nodes.map((n) => {
          const active = Math.abs(n.flow) > 10;
          const flowTone = n.flowTone ?? n.tone;
          return (
            <line
              key={n.id}
              x1={pct[n.col]}
              y1={rowPct[n.row]}
              x2="50%"
              y2="75%"
              strokeWidth={2.5}
              strokeLinecap="round"
              className={cn(
                active ? toneStroke[flowTone] : "stroke-border",
                active && "flow-line",
                n.flow < 0 && "flow-reverse",
              )}
            />
          );
        })}
      </svg>
      {all.map((n) => {
        const Icon = n.icon;
        return (
          <div
            key={n.id}
            style={{ "--flow-column": n.col, "--flow-row": n.row } as CSSProperties}
            className="relative min-w-0 self-center justify-self-start sm:justify-self-center sm:[grid-column:var(--flow-column)] sm:[grid-row:var(--flow-row)]"
          >
            <Tile
              label={n.label}
              status={n.status}
              selected={selected === n.id}
              className="h-auto w-fit"
              {...(onSelect ? { onSelect: () => onSelect(n.id) } : {})}
              {...(onSettings ? { onSettings: () => onSettings(n.id) } : {})}
            >
              <div className="flex min-w-0 items-center gap-2">
                <Icon className={cn("size-5 shrink-0", toneText[n.tone])} />
                <span className="truncate text-xs font-medium uppercase tracking-wider text-muted-foreground">
                  {n.label}
                </span>
              </div>
              <div className="mt-2 font-mono text-xl font-semibold tabular-nums sm:text-2xl">
                <span className={n.valueTone ? toneText[n.valueTone] : undefined}>{n.value}</span>
              </div>
              {n.flowLabel && <div className="mt-1 text-xs font-semibold">{n.flowLabel}</div>}
              {n.details && (
                <div className="mt-2 space-y-0.5 pr-4 font-mono text-xs text-muted-foreground">
                  {n.details}
                </div>
              )}
              {n.id !== home.id && n.showFlowCaption !== false && !n.flowLabel && (
                <div
                  className={cn(
                    "mt-3 flex min-w-0 items-center gap-1.5 pr-3 text-xs sm:hidden",
                    Math.abs(n.flow) > 10
                      ? toneText[n.flowTone ?? n.tone]
                      : "text-muted-foreground",
                  )}
                >
                  {Math.abs(n.flow) > 10 ? (
                    <>
                      {n.flow < 0 ? (
                        <ArrowUp className="size-3.5 shrink-0" />
                      ) : (
                        <ArrowDown className="size-3.5 shrink-0" />
                      )}
                      <span className="min-w-0">
                        {fmtW(Math.abs(n.flow))} {n.flow < 0 ? t("from") : t("to")} {home.label}
                      </span>
                    </>
                  ) : (
                    <span>{t("noFlow")}</span>
                  )}
                </div>
              )}
            </Tile>
          </div>
        );
      })}
    </div>
  );
}
