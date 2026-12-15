## Homeflow dashboard

- Pages keep reading through src/lib/home-data.ts (useLiveHome), backed by one per-root HomeProvider store. The browser connects directly through home-socket.ts after hydration; generated server messages are validated in home-transport.ts. The HTTP /api/status contract remains available, but is not used for live bootstrap. Domains not yet migrated and all data without VITE_HOME_WS_URL continue using deterministic mocks.
- Keep native TanStack Start SPA mode and root ssr:false; deploy only dist/client to static hosts. Build tooling may generate a server bundle, but no dashboard data path uses server functions.
- Pages: / overview, /energy, /water, /loads; shared Tile (selection, gear, status icon), HistoryChart and SettingsDialog in src/components/home. Why: identical click/gear/chart behaviour across sections.
- Shared header navigation uses the existing dropdown and Button on small screens and inline links from sm upwards. Why: accessible mobile navigation without horizontal scrolling.
- Shared EnergyFlow uses one ordered tile stack with left-side directional rails below sm and the existing grid from sm upwards. Why: keep readings legible on mobile while preserving selection, settings and desktop placement in one tile tree.
