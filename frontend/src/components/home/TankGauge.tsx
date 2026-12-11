import { cn } from "@/lib/utils";

export function TankGauge({ pct, className }: { pct: number; className?: string }) {
  return (
    <div
      className={cn(
        "relative overflow-hidden rounded-lg border-2 border-water/50 bg-muted",
        className,
      )}
    >
      <div
        className="absolute inset-x-0 bottom-0 bg-water/70 transition-all duration-700"
        style={{ height: `${pct}%` }}
      >
        <div className="h-1 w-full bg-water" />
      </div>
      {[25, 50, 75].map((m) => (
        <div
          key={m}
          className="absolute right-0 h-px w-2 bg-muted-foreground/50"
          style={{ bottom: `${m}%` }}
        />
      ))}
    </div>
  );
}
