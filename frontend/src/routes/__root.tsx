import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import {
  Outlet,
  Link,
  createRootRouteWithContext,
  useRouter,
  HeadContent,
  Scripts,
  useRouterState,
  type ErrorComponentProps,
} from "@tanstack/react-router";
import { useEffect, type ReactNode } from "react";

import { Toaster } from "sonner";
import { Activity, Menu } from "lucide-react";
import { Button } from "@/components/ui/button";
import {
  DropdownMenu,
  DropdownMenuTrigger,
  DropdownMenuContent,
  DropdownMenuItem,
} from "@/components/ui/dropdown-menu";
import { ConnectionBadge } from "@/components/home/ConnectionBadge";
import { HomeProvider } from "@/components/home/HomeProvider";
import { I18nProvider, LanguageSelector, getMessage, useI18n, type MessageKey } from "@/lib/i18n";
import appCss from "../styles.css?url";
import { reportLovableError } from "../lib/lovable-error-reporting";

function NotFoundComponent() {
  const { t } = useI18n();
  return (
    <div className="flex min-h-screen items-center justify-center bg-background px-4">
      <div className="max-w-md text-center">
        <h1 className="text-7xl font-bold text-foreground">404</h1>
        <h2 className="mt-4 text-xl font-semibold text-foreground">{t("notFoundTitle")}</h2>
        <p className="mt-2 text-sm text-muted-foreground">{t("notFoundDescription")}</p>
        <div className="mt-6">
          <Link
            to="/"
            className="inline-flex items-center justify-center rounded-md bg-primary px-4 py-2 text-sm font-medium text-primary-foreground transition-colors hover:bg-primary/90"
          >
            {t("goHome")}
          </Link>
        </div>
      </div>
    </div>
  );
}

function ErrorComponent({ error, reset }: ErrorComponentProps) {
  const { t } = useI18n();
  console.error(error);
  const router = useRouter();
  useEffect(() => {
    reportLovableError(error, { boundary: "tanstack_root_error_component" });
  }, [error]);

  return (
    <div className="flex min-h-screen items-center justify-center bg-background px-4">
      <div className="max-w-md text-center">
        <h1 className="text-xl font-semibold tracking-tight text-foreground">
          {t("pageLoadError")}
        </h1>
        <p className="mt-2 text-sm text-muted-foreground">{t("pageLoadErrorDescription")}</p>
        <div className="mt-6 flex flex-wrap justify-center gap-2">
          <button
            onClick={() => {
              router.invalidate();
              reset();
            }}
            className="inline-flex items-center justify-center rounded-md bg-primary px-4 py-2 text-sm font-medium text-primary-foreground transition-colors hover:bg-primary/90"
          >
            {t("tryAgain")}
          </button>
          <a
            href="/"
            className="inline-flex items-center justify-center rounded-md border border-input bg-background px-4 py-2 text-sm font-medium text-foreground transition-colors hover:bg-accent"
          >
            {t("goHome")}
          </a>
        </div>
      </div>
    </div>
  );
}

export const Route = createRootRouteWithContext<{ queryClient: QueryClient }>()({
  ssr: false,
  head: () => ({
    // Replace these placeholders with the app's name and description when first building the app.
    // Each content route, / included, must still set its own head(). Never add og:image or
    // twitter:image here: every page without its own would inherit the root's preview image.
    meta: [
      { charSet: "utf-8" },
      { name: "viewport", content: "width=device-width, initial-scale=1" },
      { title: getMessage("en", "appName") },
      { name: "description", content: getMessage("en", "homeDescription") },
      { name: "author", content: "Sergi Gabaldà" },
      { property: "og:title", content: getMessage("en", "appName") },
      {
        property: "og:description",
        content: getMessage("en", "homeDescription"),
      },
      { property: "og:type", content: "website" },
    ],
    links: [
      {
        rel: "stylesheet",
        href: appCss,
      },
      { rel: "preconnect", href: "https://fonts.googleapis.com" },
      {
        rel: "stylesheet",
        href: "https://fonts.googleapis.com/css2?family=Space+Grotesk:wght@500;600;700&family=JetBrains+Mono:wght@400;600&family=Inter:wght@400;500;600&display=swap",
      },
      { rel: "icon", href: "/favicon.ico", type: "image/x-icon" },
    ],
  }),
  shellComponent: RootShell,
  component: RootComponent,
  notFoundComponent: NotFoundComponent,
  errorComponent: ErrorComponent,
});

function RootShell({ children }: { children: ReactNode }) {
  return (
    <html lang="ca">
      <head>
        <HeadContent />
      </head>
      <body>
        <I18nProvider>{children}</I18nProvider>
        <Scripts />
      </body>
    </html>
  );
}

const navItems = [
  { to: "/", label: "navOverview" },
  { to: "/energy", label: "navEnergy" },
  { to: "/water", label: "navWater" },
  { to: "/loads", label: "navLoads" },
  { to: "/temperatures", label: "navTemperatures" },
] as const;

const routeMetadata = {
  "/": ["navOverview", "overviewDescription"],
  "/energy": ["navEnergy", "energyDescription"],
  "/water": ["waterStorage", "waterDescription"],
  "/loads": ["automaticLoads", "loadsDescription"],
  "/temperatures": ["temperatures", "temperaturesDescription"],
} as const satisfies Record<string, readonly [MessageKey, MessageKey]>;

function RootComponent() {
  const { queryClient } = Route.useRouteContext();

  return (
    <QueryClientProvider client={queryClient}>
      <HomeProvider>
        <RootContent />
      </HomeProvider>
      <Toaster theme="dark" position="bottom-right" />
    </QueryClientProvider>
  );
}

function RootContent() {
  const { language, t } = useI18n();
  const pathname = useRouterState({ select: (state) => state.location.pathname });
  const metadata =
    routeMetadata[pathname as keyof typeof routeMetadata] ??
    (["notFoundTitle", "notFoundDescription"] as const);
  const [titleKey, descriptionKey] = metadata;

  useEffect(() => {
    const title = `${getMessage(language, titleKey)} — ${getMessage(language, "appName")}`;
    const description = getMessage(language, descriptionKey);
    document.title = title;
    document.querySelector('meta[property="og:title"]')?.setAttribute("content", title);
    document.querySelector('meta[name="description"]')?.setAttribute("content", description);
    document.querySelector('meta[property="og:description"]')?.setAttribute("content", description);
  }, [descriptionKey, language, titleKey]);

  return (
    <div className="min-h-screen">
      <header className="sticky top-0 z-20 border-b bg-background/80 backdrop-blur">
        <div className="mx-auto grid max-w-7xl grid-cols-[minmax(0,1fr)_auto] items-center gap-6 px-4 py-3 sm:flex">
          <div className="flex min-w-0 items-center gap-2 sm:gap-3">
            <Link to="/" className="flex min-w-0 items-center gap-2 font-display text-lg font-bold">
              <Activity className="size-5 shrink-0 text-primary" />{" "}
              <span className="truncate">{t("appName")}</span>
            </Link>
            <ConnectionBadge />
            <LanguageSelector />
          </div>
          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <Button
                variant="ghost"
                size="icon"
                className="size-11 shrink-0 sm:hidden"
                aria-label={t("openNavigationMenu")}
                title={t("navigationMenu")}
              >
                <Menu />
              </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent
              align="end"
              className="w-48 sm:hidden"
              aria-label={t("pageNavigation")}
            >
              {navItems.map((n) => (
                <DropdownMenuItem key={n.to} asChild>
                  <Link
                    to={n.to}
                    activeOptions={{ exact: true }}
                    className="min-h-11"
                    activeProps={{ className: "bg-secondary text-foreground" }}
                  >
                    {t(n.label)}
                  </Link>
                </DropdownMenuItem>
              ))}
            </DropdownMenuContent>
          </DropdownMenu>
          <nav aria-label={t("pageNavigation")} className="hidden gap-1 sm:flex">
            {navItems.map((n) => (
              <Link
                key={n.to}
                to={n.to}
                activeOptions={{ exact: true }}
                className="shrink-0 rounded-lg px-3 py-1.5 text-sm font-medium text-muted-foreground transition hover:text-foreground"
                activeProps={{ className: "bg-secondary text-foreground" }}
              >
                {t(n.label)}
              </Link>
            ))}
          </nav>
        </div>
      </header>
      <main className="mx-auto max-w-7xl px-4 py-8">
        <Outlet />
      </main>
    </div>
  );
}
