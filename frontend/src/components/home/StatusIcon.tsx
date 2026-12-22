import { AlertTriangle, RefreshCw, XCircle } from "lucide-react";
import type { Status } from "@/lib/home-data";
import { useI18n } from "@/lib/i18n";
import { cn } from "@/lib/utils";

export function StatusIcon({
  status,
  className,
}: {
  status?: Status | undefined;
  className?: string;
}) {
  const { t } = useI18n();
  if (!status) return null;
  const common = cn("size-4", className);
  if (status === "syncing")
    return (
      <RefreshCw
        aria-label={t("statusSyncing")}
        className={cn(common, "animate-spin text-info [animation-duration:2s]")}
      />
    );
  if (status === "warning")
    return <AlertTriangle aria-label={t("statusWarning")} className={cn(common, "text-warning")} />;
  return <XCircle aria-label={t("statusError")} className={cn(common, "text-destructive")} />;
}
