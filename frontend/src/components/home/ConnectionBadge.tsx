import { useHomeConnection } from "@/lib/home-store";
import type { HomeConnectionStatus } from "@/lib/home-types";
import { cn } from "@/lib/utils";

const labels: Record<HomeConnectionStatus, string> = {
  connecting: "Connecting",
  connected: "Live",
  reconnecting: "Reconnecting",
  disconnected: "Offline",
  error: "Connection error",
  mock: "Mock live",
};

const dotClasses: Record<HomeConnectionStatus, string> = {
  connecting: "bg-warning animate-pulse",
  connected: "bg-primary",
  reconnecting: "bg-warning animate-pulse",
  disconnected: "bg-muted-foreground",
  error: "bg-destructive",
  mock: "bg-primary",
};

export function ConnectionBadge() {
  const status = useHomeConnection();
  const label = labels[status];

  return (
    <span
      role="status"
      aria-live="polite"
      aria-atomic="true"
      title={`Home data connection: ${label}`}
      className="inline-flex shrink-0 items-center gap-1.5 rounded-full border bg-surface px-2.5 py-1 text-[11px] font-medium text-muted-foreground"
    >
      <span aria-hidden="true" className={cn("size-1.5 rounded-full", dotClasses[status])} />
      <span className="max-[379px]:sr-only">{label}</span>
    </span>
  );
}
