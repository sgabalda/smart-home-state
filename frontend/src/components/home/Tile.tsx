import { Settings } from "lucide-react";
import type { ReactNode } from "react";
import type { Status } from "@/lib/home-data";
import { useI18n } from "@/lib/i18n";
import { cn } from "@/lib/utils";
import { StatusIcon } from "./StatusIcon";

type Props = {
  label: string;
  children: ReactNode;
  status?: Status | undefined;
  selected?: boolean;
  onSelect?: () => void;
  onSettings?: (() => void) | undefined;
  className?: string;
};

export function Tile({
  label,
  children,
  status,
  selected,
  onSelect,
  onSettings,
  className,
}: Props) {
  const { t } = useI18n();
  const base = cn(
    "relative h-full w-full rounded-xl border bg-card p-4 text-left text-card-foreground shadow-panel transition",
    selected ? "border-primary ring-2 ring-primary/40" : onSelect && "hover:border-primary/50",
    className,
  );
  return (
    <div className="relative h-full">
      {onSelect ? (
        <button
          type="button"
          aria-pressed={!!selected}
          aria-label={label}
          onClick={onSelect}
          className={base}
        >
          {children}
        </button>
      ) : (
        <div className={base}>{children}</div>
      )}
      <StatusIcon status={status} className="pointer-events-none absolute bottom-2.5 right-2.5" />
      {selected && onSettings && (
        <button
          type="button"
          aria-label={t("settingsTitle", { name: label })}
          onClick={onSettings}
          className="absolute -right-2.5 -top-2.5 z-10 grid size-8 place-items-center rounded-full bg-primary text-primary-foreground shadow-panel transition hover:scale-110"
        >
          <Settings className="size-4" />
        </button>
      )}
    </div>
  );
}
