## Development

Prefer working locally? You need Node.js and npm — [install with nvm](https://github.com/nvm-sh/nvm#installing-and-updating).

```sh
git clone <this-repository-url>
cd <repository-name>
npm i
npm run dev
```

## Static deployment on a Raspberry Pi

The dashboard runs entirely in the browser. Keep the TanStack Start build tooling
on your development machine; no Node.js or Bun process is needed on the Pi.

1. Install dependencies with `bun install` (or `npm install`).
2. The production build reads `VITE_HOME_WS_URL=/ws` from `.env.production`,
   matching the WebSocket upgrade route in `nginx.conf`. For local development,
   optionally override it in `.env.local`:

   ```dotenv
   VITE_HOME_WS_URL=/ws
   ```

3. Run `bun run build` (or `npm run build`).
4. Copy **only the contents of `dist/client/`** to the nginx root.
   This directory contains `index.html` and browser assets. Do not deploy or run
   the generated server bundle or `.output/server`.

The static HTML shell is produced at build time; all page rendering, initial HTTP
loading, and WebSocket updates happen in the browser. Nginx's `try_files` fallback
supports direct links and refreshes on `/energy`, `/water`, and `/loads` when
self-hosting.

The WebSocket URL is compiled into the browser bundle: rebuild after changing
it. The production default `/ws` uses the current host and automatically selects
`ws` or `wss`. It is public, so **never put API tokens or other secrets in `VITE_*`
variables**. The old `HOME_API_URL` and `HOME_API_TOKEN` server settings are no
longer used. If the backend requires a private token, inject it in your existing
backend or secured local proxy, not in the frontend. Prefer a same-origin
WebSocket endpoint via Nginx; use `wss://` when serving over HTTPS.

## Home backend integration

The dashboard opens its WebSocket after browser hydration. The server sends a
`snapshot` message first, followed by full `update` messages. Both carry the
generated `SystemStatus` shape; each message replaces the current system status.
The existing HTTP `GET /api/status` contract is retained for non-live/future
requests, such as historical data.

- `VITE_HOME_WS_URL`: browser WebSocket endpoint, for example `ws://localhost:8081/ws` in local development or `/ws` through the same-origin Nginx proxy. The connection wrapper owns reconnect backoff and cleanup.

The generated message types are declared from the shared backend contract. Runtime
validation happens in `src/lib/home-transport.ts`. The received
`SystemStatus.energy` and `SystemStatus.temperatures` readings drive solar
production, discarded solar power, grid power, home consumption, and battery
readings on both overview and energy pages. Other domain readings remain
deterministic mocks until those domains are migrated. With no WebSocket URL
configured, the existing mock socket continues to provide sample updates.
The current socket contract is server-to-client only; define typed client message
variants when the first user-update operation is introduced.

## Languages

The dashboard supports English and Catalan. Use the `EN`/`CA` controls beside
the connection status to switch languages. Keep frontend interface copy and
localized app names in `src/lib/i18n.tsx`.

## Built with

- TanStack Start
- TypeScript
- React
- Tailwind CSS
