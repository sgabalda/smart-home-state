import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { I18nProvider, LanguageSelector, useI18n } from "@/lib/i18n";

function TranslatedHint() {
  const { t } = useI18n();
  return (
    <>
      <p>{t("overviewHint")}</p>
      <p>{t("appName")}</p>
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

    fireEvent.click(screen.getByRole("button", { name: "EN" }));
    expect(screen.getByText("Live readings from around the house")).toBeInTheDocument();
    expect(document.documentElement).toHaveAttribute("lang", "en");

    fireEvent.click(screen.getByRole("button", { name: "CA" }));
    expect(screen.getByText("Lectures en directe de la casa")).toBeInTheDocument();
    expect(document.documentElement).toHaveAttribute("lang", "ca");
  });
});
