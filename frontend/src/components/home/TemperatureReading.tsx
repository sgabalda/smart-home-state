import { Thermometer, Wind } from "lucide-react";
import type { HomeData } from "@/lib/home-types";
import { useI18n } from "@/lib/i18n";
import { cn } from "@/lib/utils";

export function TemperatureReading({
  temperature,
  compact = false,
}: {
  temperature: HomeData["temps"][number];
  compact?: boolean;
}) {
  const { t, itemLabel } = useI18n();
  return (
    <div className={cn("flex gap-3", compact ? "items-center justify-between" : "flex-col")}>
      <div className="flex min-w-0 items-center gap-2">
        <Thermometer className="size-4 shrink-0 text-solar" />
        <span className="truncate text-sm text-muted-foreground">
          {itemLabel(temperature.id, temperature.label)}
        </span>
      </div>
      {temperature.fan ? (
        <div className="flex items-center gap-1.5">
          <Wind
            aria-hidden="true"
            className={cn("size-4", temperature.fan.on ? "text-primary" : "text-muted-foreground")}
          />
          <span
            className={cn(
              "text-xs font-semibold uppercase",
              temperature.fan.on ? "text-primary" : "text-muted-foreground",
            )}
          >
            {temperature.fan.on ? t("fanOn") : t("fanOff")}
          </span>
        </div>
      ) : temperature.heaterState ? (
        <span
          className={cn(
            "w-fit rounded-full px-2.5 py-0.5 text-xs font-semibold uppercase",
            temperature.heaterState === "hot"
              ? "bg-destructive/15 text-destructive"
              : "bg-info/15 text-info",
          )}
        >
          {t(temperature.heaterState === "hot" ? "stateHot" : "stateCold")}
        </span>
      ) : null}
      <span className="font-mono text-2xl font-semibold tabular-nums">
        {temperature.value.toFixed(1)}°C
      </span>
    </div>
  );
}
