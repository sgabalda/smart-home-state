import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { TemperatureReading } from "@/components/home/TemperatureReading";
import { Dialog, DialogContent, DialogTitle } from "@/components/ui/dialog";
import { series } from "@/lib/home-data";
import { getMessage, I18nProvider, LanguageSelector, useI18n } from "@/lib/i18n";

function TranslatedHint() {
  const { t } = useI18n();
  return (
    <>
      <p>{t("overviewHint")}</p>
      <p>{t("appName")}</p>
      <TemperatureReading
        temperature={{
          id: "outdoor",
          label: "External outdoor label",
          value: 20,
          status: undefined,
        }}
      />
      <TemperatureReading
        temperature={{
          id: "batteries-closet",
          label: "External closet label",
          value: 20,
          status: undefined,
        }}
      />
    </>
  );
}

describe("frontend translations", () => {
  it("defaults to Catalan and allows switching between Catalan and English", () => {
    localStorage.clear();
    render(
      <I18nProvider>
        <LanguageSelector />
        <TranslatedHint />
      </I18nProvider>,
    );

    expect(screen.getByText("Lectures en directe de la casa")).toBeInTheDocument();
    expect(document.documentElement).toHaveAttribute("lang", "ca");
    expect(screen.getByText("Ca l'espiga")).toBeInTheDocument();
    expect(screen.getByText("Exterior")).toBeInTheDocument();
    expect(screen.getByText("Armari de bateries")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "EN" }));
    expect(screen.getByText("Live readings from around the house")).toBeInTheDocument();
    expect(document.documentElement).toHaveAttribute("lang", "en");
    expect(localStorage.getItem("homeflow-language")).toBe("en");
    expect(screen.getByText("Outdoors")).toBeInTheDocument();
    expect(screen.getByText("Batteries closet")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "CA" }));
    expect(screen.getByText("Lectures en directe de la casa")).toBeInTheDocument();
    expect(document.documentElement).toHaveAttribute("lang", "ca");
    expect(localStorage.getItem("homeflow-language")).toBe("ca");
  });

  it("restores the saved language after mounting", () => {
    localStorage.setItem("homeflow-language", "en");

    render(
      <I18nProvider>
        <TranslatedHint />
      </I18nProvider>,
    );

    expect(screen.getByText("Live readings from around the house")).toBeInTheDocument();
    expect(document.documentElement).toHaveAttribute("lang", "en");
  });

  it("formats translated message values through getMessage and chart series", () => {
    expect(getMessage("ca", "settingsTitle", { name: "dipòsit" })).toBe("Configuració: dipòsit");
    expect(series(1, "30d", 10, 0, -Infinity, Infinity, "ca")[2]?.label).toBe("Dia 3");
  });

  it("lets shared UI components render without an I18nProvider", () => {
    render(
      <Dialog open>
        <DialogContent>
          <DialogTitle>Test dialog</DialogTitle>
        </DialogContent>
      </Dialog>,
    );

    expect(screen.getByText("Tanca")).toBeInTheDocument();
  });
});
