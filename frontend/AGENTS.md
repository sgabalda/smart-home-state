## Homeflow dashboard

- Pages keep reading through src/lib/home-data.ts (useLiveHome), backed by one per-root HomeProvider store. Browser HTTP bootstrap and WebSocket adapters live in home-api.ts, home-transport.ts and home-socket.ts, with deterministic mocks until VITE_HOME_API_URL/VITE_HOME_WS_URL are configured. Bootstrap completes before the socket starts. Why: shared live state without stale HTTP responses overwriting socket updates.
- Keep native TanStack Start SPA mode and root ssr:false; deploy only dist/client to static hosts. Build tooling may generate a server bundle, but no dashboard data path uses server functions.
- Pages: / overview, /energy, /water, /loads; shared Tile (selection, gear, status icon), HistoryChart and SettingsDialog in src/components/home. Why: identical click/gear/chart behaviour across sections.
- Shared header navigation uses the existing dropdown and Button on small screens and inline links from sm upwards. Why: accessible mobile navigation without horizontal scrolling.
- Shared EnergyFlow uses one ordered tile stack with left-side directional rails below sm and the existing grid from sm upwards. Why: keep readings legible on mobile while preserving selection, settings and desktop placement in one tile tree.
