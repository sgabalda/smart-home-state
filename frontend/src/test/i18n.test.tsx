import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { TemperatureReading } from "@/components/home/TemperatureReading";
import { I18nProvider, LanguageSelector, useI18n } from "@/lib/i18n";

function TranslatedHint() {
  const { t } = useI18n();
  return (
    <>
      <p>{t("overviewHint")}</p>
      <p>{t("appName")}</p>
      <TemperatureReading
        temperature={{ id: "outdoor", label: "Outdoors", value: 20, status: undefined }}
      />
      <TemperatureReading
        temperature={{
          id: "batteries-closet",
          label: "Batteries closet",
          value: 20,
          status: undefined,
        }}
      />
    </>
  );
}

describe("frontend translations", () => {
  it("defaults to Catalan and allows switching between Catalan and English", () => {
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
    expect(screen.getByText("Outdoors")).toBeInTheDocument();
    expect(screen.getByText("Batteries closet")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "CA" }));
    expect(screen.getByText("Lectures en directe de la casa")).toBeInTheDocument();
    expect(document.documentElement).toHaveAttribute("lang", "ca");
  });
});
