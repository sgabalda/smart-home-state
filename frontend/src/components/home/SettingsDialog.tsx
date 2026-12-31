import { useEffect, useState } from "react";
import { toast } from "sonner";
import { BatteriesClosetSettingsDialog } from "@/components/home/BatteriesClosetSettingsDialog";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  DialogDescription,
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
import { Switch } from "@/components/ui/switch";
import { settingsFor, type SettingField } from "@/lib/home-data";
import { useI18n } from "@/lib/i18n";

const store: Record<string, SettingField[]> = {};

export function SettingsDialog({
  id,
  title,
  open,
  onOpenChange,
}: {
  id: string | null;
  title: string;
  open: boolean;
  onOpenChange: (o: boolean) => void;
}) {
  if (id === "batteries-closet")
    return <BatteriesClosetSettingsDialog title={title} open={open} onOpenChange={onOpenChange} />;

  return <LocalSettingsDialog id={id} title={title} open={open} onOpenChange={onOpenChange} />;
}

function LocalSettingsDialog({
  id,
  title,
  open,
  onOpenChange,
}: {
  id: string | null;
  title: string;
  open: boolean;
  onOpenChange: (o: boolean) => void;
}) {
  const { t } = useI18n();
  const [fields, setFields] = useState<SettingField[]>([]);
  useEffect(() => {
    if (open && id) setFields((store[id] ?? settingsFor[id] ?? []).map((f) => ({ ...f })));
  }, [open, id]);
  const set = (key: string, value: SettingField["value"]) =>
    setFields((fs) => fs.map((f) => (f.key === key ? { ...f, value } : f)));

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{t("settingsTitle", { name: title })}</DialogTitle>
          <DialogDescription>{t("settingsDescription")}</DialogDescription>
        </DialogHeader>
        <div className="grid gap-4 py-2">
          {fields.map((f) => {
            const selectedOption = f.options?.find((option) => option === f.value);
            return (
              <div key={f.key} className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-4">
                <Label htmlFor={`s-${f.key}`}>{t(f.label)}</Label>
                {f.kind === "switch" ? (
                  <Switch
                    id={`s-${f.key}`}
                    checked={!!f.value}
                    onCheckedChange={(v) => set(f.key, v)}
                  />
                ) : f.kind === "select" ? (
                  <Select value={String(f.value)} onValueChange={(v) => set(f.key, v)}>
                    <SelectTrigger id={`s-${f.key}`} className="w-44">
                      <SelectValue>
                        {selectedOption ? t(selectedOption) : String(f.value)}
                      </SelectValue>
                    </SelectTrigger>
                    <SelectContent>
                      {f.options?.map((o) => (
                        <SelectItem key={o} value={o}>
                          {t(o)}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                ) : (
                  <div className="flex items-center gap-2">
                    <Input
                      id={`s-${f.key}`}
                      type="number"
                      className="w-28"
                      value={String(f.value)}
                      onChange={(e) => set(f.key, Number(e.target.value))}
                    />
                    {f.unit && <span className="w-6 text-xs text-muted-foreground">{f.unit}</span>}
                  </div>
                )}
              </div>
            );
          })}
        </div>
        <DialogFooter>
          <Button variant="outline" onClick={() => onOpenChange(false)}>
            {t("cancel")}
          </Button>
          <Button
            onClick={() => {
              if (id) store[id] = fields;
              onOpenChange(false);
              toast.success(t("settingsSaved", { name: title }));
            }}
          >
            {t("save")}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
