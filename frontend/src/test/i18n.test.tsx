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
  it("switches between English and Catalan from the language links", () => {
    render(
      <I18nProvider>
        <LanguageSelector />
        <TranslatedHint />
      </I18nProvider>,
    );

    expect(screen.getByText("Live readings from around the house")).toBeInTheDocument();
    expect(screen.getByText("Homeflow")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "CA" }));
    expect(screen.getByText("Lectures en directe de la casa")).toBeInTheDocument();
    expect(screen.getByText("Flux de la llar")).toBeInTheDocument();
    expect(document.documentElement).toHaveAttribute("lang", "ca");

    fireEvent.click(screen.getByRole("button", { name: "EN" }));
    expect(screen.getByText("Live readings from around the house")).toBeInTheDocument();
    expect(document.documentElement).toHaveAttribute("lang", "en");
  });
});
