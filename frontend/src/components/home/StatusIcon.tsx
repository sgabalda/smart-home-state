import { AlertTriangle, RefreshCw, XCircle } from "lucide-react";
import type { Status } from "@/lib/home-data";
import { cn } from "@/lib/utils";

export function StatusIcon({
  status,
  className,
}: {
  status?: Status | undefined;
  className?: string;
}) {
  if (!status) return null;
  const common = cn("size-4", className);
  if (status === "syncing")
    return (
      <RefreshCw
        aria-label="Syncing"
        className={cn(common, "animate-spin text-info [animation-duration:2s]")}
      />
    );
  if (status === "warning")
    return <AlertTriangle aria-label="Warning" className={cn(common, "text-warning")} />;
  return <XCircle aria-label="Error" className={cn(common, "text-destructive")} />;
}
