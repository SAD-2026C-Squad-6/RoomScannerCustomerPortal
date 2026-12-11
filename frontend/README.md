# RoomScanner Customer Portal — Frontend

React + Vite, **Medium: modularized components**. The folders follow the FE container diagram
(`docs/diagram/FE docs/CP-frontend-container.md`).

## Run

```bash
npm install
cp .env.example .env.local   # VITE_USE_MOCKS=true answers API calls from src/mocks
npm run dev                  # http://localhost:5173 · /api and /ws are proxied to http://localhost:8080
npm test                     # Vitest
npm run lint                 # oxlint
npm run build
```

Docker: `docker build -t cp-frontend .` serves the build with nginx and proxies `/api` and `/ws` to the
`backend` service.

## Layout

```
src/
├── app/                 Pages wiring: routeConfig (Route config), security/guards (Security config), layout
├── modules/<feature>/   12 feature modules, each with ui/ · hooks/ · services/ and an index.js
├── shared/
│   ├── ui/              Common UI: Button, Label (FE-M01)
│   ├── state/           Shared state, Zustand: auth, membership, notifications, booking draft (FE-L05)
│   ├── http/            HTTP library: Bearer token, one refresh on 401, one ApiError shape (FE-S03)
│   ├── config/          URL configs: API paths and browser routes (FE-S02)
│   └── socket/          Socket client for WS /ws/notifications
└── mocks/               MSW mocks from the API contract: one file per module in handlers/, listed in handlers.js
```

## Rules (checked in review)

- `ui/` renders only. It never imports a service, `httpClient`, axios or a store; it uses its module's hooks.
- `hooks/` call services and read or write Shared state.
- `services/` are the only code that calls the backend, always through `shared/http/httpClient`.
- Other code imports a module only through its `index.js`.
- Each Shared state value has one writer (see the read/write table in the FE container doc).
- New endpoints: add the path to `shared/config/apiPaths.js`, and a mock (with a test) to the module's file in `src/mocks/handlers/`. A new file is added to the list in `src/mocks/handlers.js`.

`src/modules/auth` (login) is the worked example of the full UI → hook → service chain.
