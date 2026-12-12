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
├── app/                 Route config, security/guards (Security config), layout
├── pages/               Pages: one thin file per URL, composing module components (e.g. RoomDetailPage)
├── modules/<feature>/   12 feature modules, each with ui/ · hooks/ · services/ and an index.js that exports components
├── shared/
│   ├── ui/              Common UI: Button, Label (FE-M01)
│   ├── state/           Shared state, Zustand: auth, membership, notifications, booking draft (FE-L05)
│   ├── http/            HTTP library: Bearer token, one refresh on 401, one ApiError shape (FE-S03)
│   ├── config/          URL configs: API paths and browser routes (FE-S02)
│   └── socket/          Socket client for WS /ws/notifications
└── mocks/               MSW handlers, copied from the API contract examples
```

## Rules (checked in review)

- `ui/` renders only. It never imports a service, `httpClient`, axios or a store; it uses its module's hooks.
- `hooks/` call services and read or write Shared state.
- `services/` are the only code that calls the backend, always through `shared/http/httpClient`.
- Other code imports a module only through its `index.js`. A module exports **components, not pages**, and never
  imports another module or a page.
- Every URL has one thin page in `src/pages/`: it reads the route ids (`useParams`) and passes them to module
  components as props. A page may show several modules, e.g. `RoomDetailPage` = `RoomDetails` (room) +
  `BookingPanel` (booking). `routeConfig` imports pages only from `src/pages`.
- Links use the builders in `shared/config/routes.js` (`toRoom(providerId, roomId)`, `toProvider`, …), never a
  pattern such as `:providerId`.
- The session (signed in, role) is read with `useSession()` from `shared/state/authStore`.
- Each Shared state value has one writer (see the read/write table in the FE container doc).
- New endpoints: add the path to `shared/config/apiPaths.js` and a mock to `src/mocks/handlers.js`.

The login is the worked example of the full chain: `pages/LoginPage` → `LoginForm` (UI) → `useLogin` (hook) →
`authService` (service).
