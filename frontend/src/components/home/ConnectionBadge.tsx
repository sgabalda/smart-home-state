import { useHomeConnection } from "@/lib/home-store";
import type { HomeConnectionStatus } from "@/lib/home-types";
import { useI18n } from "@/lib/i18n";
import { cn } from "@/lib/utils";

const labelKeys: Record<
  HomeConnectionStatus,
  | "connectionConnecting"
  | "connectionLive"
  | "connectionReconnecting"
  | "connectionOffline"
  | "connectionError"
  | "connectionMock"
> = {
  connecting: "connectionConnecting",
  connected: "connectionLive",
  reconnecting: "connectionReconnecting",
  disconnected: "connectionOffline",
  error: "connectionError",
  mock: "connectionMock",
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
  const { t } = useI18n();
  const label = t(labelKeys[status]);

  return (
    <span
      role="status"
      aria-live="polite"
      aria-atomic="true"
      title={t("connectionTitle", { status: label })}
      className="inline-flex shrink-0 items-center gap-1.5 rounded-full border bg-surface px-2.5 py-1 text-[11px] font-medium text-muted-foreground"
    >
      <span aria-hidden="true" className={cn("size-1.5 rounded-full", dotClasses[status])} />
      <span className="max-[379px]:sr-only">{label}</span>
    </span>
  );
}
