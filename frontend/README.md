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
2. Optionally set the public endpoint URLs in `.env.local` before building:

   ```dotenv
   VITE_HOME_API_URL=/api/snapshot
   VITE_HOME_WS_URL=ws://homeflow.local/ws
   ```

3. Run `bun run build` (or `npm run build`).
4. Copy **only the contents of `dist/client/`** to the nginx root.
   This directory contains `index.html` and browser assets. Do not deploy or run
   the generated server bundle or `.output/server`.

The static HTML shell is produced at build time; all page rendering, initial HTTP
loading, and WebSocket updates happen in the browser. Nginx's `try_files` fallback
supports direct links and refreshes on `/energy`, `/water`, and `/loads` when
self-hosting.

Endpoint settings are compiled into the browser bundle: rebuild after changing
them. They are public, so **never put API tokens or other secrets in `VITE_*`
variables**. The old `HOME_API_URL` and `HOME_API_TOKEN` server settings are no
longer used. If the backend requires a private token, inject it in your existing
backend or secured local proxy, not in the frontend. Prefer same-origin HTTP and
WebSocket endpoints via Nginx to avoid CORS; use `wss://` when serving over HTTPS.

## Home backend integration

The dashboard currently uses deterministic mocks through the same adapters intended for the real backend:

- `VITE_HOME_API_URL`: browser HTTP endpoint returning one complete home snapshot. The request starts after the app mounts, has a five-second timeout, and uses same-origin cookies when applicable. Adapt `transformHttpData` in `src/lib/home-transport.ts` when the response contract is known.
- `VITE_HOME_WS_URL`: browser WebSocket endpoint sending incremental JSON patches. Adapt `transformWsMessage` in the same file for the real message contract. The wrapper owns one connection, reconnect backoff and cleanup.

Both transports feed the shared store behind `useLiveHome()`. With neither URL configured, the initial load and three-second incremental updates remain in mock mode. The socket starts after bootstrap resolves (or fails), preventing older HTTP data from overwriting live patches. A failed HTTP request leaves the fallback readings in place while the socket can recover them; fallback readings are sample data, not cached measurements.

## Built with

- TanStack Start
- TypeScript
- React
- Tailwind CSS
