import { useEffect, useState } from "react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import type { BatteriesClosetFanMode, components } from "@/generated/api-types";
import { getMessage, useI18n } from "@/lib/i18n";
import { z } from "zod";

type BatteriesClosetSettings = components["schemas"]["BatteriesClosetSettings"] & {
  fanMode: BatteriesClosetFanMode;
};

const settingsSchema = z
  .object({
    revision: z
      .object({ startedAt: z.string(), sequence: z.number().int().nonnegative() })
      .strict(),
    goalBatteriesClosetTemperature: z.number().finite(),
    fanMode: z.enum(["off", "on", "automatic"]),
  })
  .strict();

type Range = components["schemas"]["RangeDouble"];
const rangeSchema = z.object({ start: z.number(), end: z.number() }).strict();

class SettingsRequestError extends Error {
  constructor(readonly status: number) {
    super(`Settings request failed with status ${status}`);
  }
}

class SettingsConflictError extends Error {
  constructor(readonly settings: BatteriesClosetSettings) {
    super("Settings changed before they could be saved");
  }
}

class SettingsRangeError extends Error {
  constructor(readonly range: Range) {
    super("Value set out of range");
  }
}

async function readSettings(signal?: AbortSignal): Promise<BatteriesClosetSettings> {
  const response = await fetch("/api/forms/batteries-closet", signal ? { signal } : {});
  if (!response.ok) throw new SettingsRequestError(response.status);
  return settingsSchema.parse(await response.json());
}

async function saveSettings(settings: BatteriesClosetSettings): Promise<void> {
  const response = await fetch("/api/forms/batteries-closet", {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(settings),
  });
  if (response.status === 204) return;
  if (response.status === 409) {
    throw new SettingsConflictError(settingsSchema.parse(await response.json()));
  }
  if (response.status === 422) {
    throw new SettingsRangeError(rangeSchema.parse(await response.json()));
  }
  throw new SettingsRequestError(response.status);
}

export function BatteriesClosetSettingsDialog({
  title,
  open,
  onOpenChange,
}: {
  title: string;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const { t, language } = useI18n();
  const [settings, setSettings] = useState<BatteriesClosetSettings | null>(null);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!open) return;
    const controller = new AbortController();
    setSettings(null);
    setError(null);
    setLoading(true);
    void readSettings(controller.signal)
      .then(setSettings)
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) {
          setError(getMessage(language, "settingsLoadFailed"));
          console.error("Failed to load batteries closet settings", cause);
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [open, language]);

  const updateSettings = (patch: Partial<BatteriesClosetSettings>) => {
    setError(null);
    setSettings((current) => (current ? { ...current, ...patch } : current));
  };

  const save = async () => {
    if (!settings) return;
    setSaving(true);
    setError(null);
    try {
      await saveSettings(settings);
      toast.success(t("settingsSaved", { name: title }));
      onOpenChange(false);
    } catch (cause) {
      if (cause instanceof SettingsConflictError) {
        setSettings(cause.settings);
        setError(t("settingsChangedReloaded"));
      } else if (cause instanceof SettingsRequestError && cause.status === 503) {
        setError(t("settingsTemporarilyUnavailable"));
        console.error("Batteries closet settings service is unavailable", cause);
      } else if (cause instanceof SettingsRangeError) {
        setError(
          t("settingsValidationFailedRange", {
            min: cause.range.start,
            max: cause.range.end,
          }),
        );
        console.error("Setting out of range", cause);
      } else {
        setError(t("settingsSaveFailed"));
        console.error("Failed to save batteries closet settings", cause);
      }
    } finally {
      setSaving(false);
    }
  };

  return (
    <Dialog
      open={open}
      onOpenChange={(nextOpen) => {
        if (!saving) onOpenChange(nextOpen);
      }}
    >
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{t("settingsTitle", { name: title })}</DialogTitle>
          <DialogDescription>{t("settingsDescription")}</DialogDescription>
        </DialogHeader>
        {loading ? (
          <p role="status" className="py-2 text-sm text-muted-foreground">
            {t("loadingSettings")}
          </p>
        ) : (
          <div className="grid gap-4 py-2">
            {settings && (
              <>
                <div className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-4">
                  <Label htmlFor="batteries-closet-goal-temperature">
                    {t("temperatureTarget")}
                  </Label>
                  <div className="flex items-center gap-2">
                    <Input
                      id="batteries-closet-goal-temperature"
                      type="number"
                      step="0.1"
                      className="w-28"
                      value={settings.goalBatteriesClosetTemperature}
                      onChange={(event) =>
                        updateSettings({
                          goalBatteriesClosetTemperature: Number(event.target.value),
                        })
                      }
                    />
                    <span className="w-6 text-xs text-muted-foreground">°C</span>
                  </div>
                </div>
                <div className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-4">
                  <Label htmlFor="batteries-closet-fan-mode">{t("batteryFanMode")}</Label>
                  <Select
                    value={settings.fanMode}
                    onValueChange={(fanMode: BatteriesClosetFanMode) => updateSettings({ fanMode })}
                  >
                    <SelectTrigger id="batteries-closet-fan-mode" className="w-44">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="automatic">{t("modeAutomatic")}</SelectItem>
                      <SelectItem value="on">{t("modeOn")}</SelectItem>
                      <SelectItem value="off">{t("modeOff")}</SelectItem>
                    </SelectContent>
                  </Select>
                </div>
              </>
            )}
          </div>
        )}
        {error && (
          <p role="alert" className="text-sm text-destructive">
            {error}
          </p>
        )}
        <DialogFooter>
          <Button variant="outline" disabled={saving} onClick={() => onOpenChange(false)}>
            {t("cancel")}
          </Button>
          <Button disabled={!settings || loading || saving} onClick={save}>
            {t("save")}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
