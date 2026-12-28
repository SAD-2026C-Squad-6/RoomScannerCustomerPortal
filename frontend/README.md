# RoomScanner Customer Portal — Frontend

React + Vite, **Medium: modularized components**. The folders follow the FE container diagram
(`docs/diagram/m2_diagram/FE docs/CP-frontend-container.md`).

## Run

```bash
npm ci
cp .env.example .env.local   # VITE_USE_MOCKS=true answers API calls from src/mocks; false uses the real backend
npm run dev                  # http://localhost:5173 · /api and /ws are proxied to http://localhost:8080
npm test                     # Vitest
npm run lint                 # oxlint
npm run build
```

Docker: `docker build -t cp-frontend .` serves the build with nginx and proxies `/api` and `/ws` to the
`backend` service.

## Refresh the nginx pin (#81)

The Dockerfile pins both the Alpine tag and a multi-platform digest. Rebuilding the same pin keeps
the same nginx base. Check for security patches before each release and when a fix is announced.

1. Inspect the patch tag or updated stable line with `docker buildx imagetools inspect nginx:1.30-alpine`
   (use the chosen tag). Copy the top-level **Digest** from the image index. Individual platform digests
   only cover one architecture. Keep support for the upstream DNS resolver in `nginx.conf`.
2. Update the tag and digest together in `frontend/Dockerfile` on a branch. From `infra` in an isolated
   development stack, run `docker compose build --pull frontend` and `docker compose up -d --wait`.
3. Run `docker compose exec frontend nginx -t`. Check the home page and
   `http://localhost:5173/api/actuator/health` (adjust the port if configured). Recreate the backend with
   `docker compose up -d --no-deps --force-recreate --wait backend` and repeat the health check after
   the five-second DNS cache expires. Keep the frontend running. Verify that the backend IP actually
   changed before claiming DNS recovery. Record the digest, platform and results in the PR.

   Recreating the backend often gives it the same IP again. To force a new one, let another container take the old address first:

   ```bash
   docker compose rm -sf backend
   docker run -d --rm --name hold-ip --network roomscanner-cp_default redis:7-alpine
   docker compose up -d --no-deps --wait backend
   docker stop hold-ip
   ```

## Layout

```
src/
├── app/                 Route config, security/guards (Security config), layout
├── pages/               Pages: one thin file per URL, composing module components (e.g. RoomDetailPage)
├── modules/<feature>/   13 feature modules (admin, auth, booking, event, home, membership, notification, payment, profile, provider, rating, room, search), each with ui/ · hooks/ · services/ (plus constants/ · utils/ when needed) and an index.js that exports components
├── shared/
│   ├── ui/              Common UI used by two or more modules (FE-M01): Button and buttonClass, Label, ErrorBox, Panel, PageHeader,
│   │                    RatingLabel, RatingStars, ArchFrame, BrandMark
│   ├── hooks/           Hooks used by two or more modules, e.g. usePolling
│   ├── state/           Shared state, Zustand: authStore, membershipStore, notificationStore, bookingDraftStore (FE-L05)
│   ├── http/            HTTP library: Bearer token, one refresh on 401, one ApiError shape (FE-S03)
│   ├── config/          URL configs: API paths and browser routes (FE-S02)
│   └── socket/          Socket client for WS /ws/notifications
├── styles/global.css    Tailwind import, design tokens (@theme) and base styles
└── mocks/               MSW mocks from the API contract: one file per module in handlers/, listed in handlers.js
```

## Styling

[Tailwind CSS](https://tailwindcss.com) v4, through the `@tailwindcss/vite` plugin. There is no config file and no
component `.css` files: style with utility classes in `className`. The one exception is `modules/home/home.css`: the
homepage scene (3D hotel, slides, light) needs keyframes and layered rules that utility classes can't express.

- Colours and fonts come from the tokens in `src/styles/global.css` (`@theme`). The theme is ivory and gold with
  emerald for the header, footer and Premium; the `--rs-*` variables hold the values.
  - Own names: `primary` (links and accents), `gold` with `on-gold` (main buttons), `gold-ink` (gold icons and stars on ivory), `premium` with `on-premium`
    (Premium card), `danger`.
  - Tailwind's usual names point at the theme, so older classes still fit: `white` is the card surface (not pure
    white), `gray-50`/`gray-100`/`slate-100` the soft background (`slate-100`: a notice that is read), `slate-200`/`slate-300` the lines, `gray-600` the muted text,
    `gray-900` the text, and `green`/`amber`/`red` the confirmed, waiting and error states.
  - Fonts: `font-heading` (Cormorant Garamond, titles), `font-display` (Cinzel, the logo and fixed English titles: it has no Vietnamese letters) and `font-sans`
    (Josefin Sans, everything else).
  - Add a token there instead of repeating a hex value.
- Decorative animations play once and stop with reduced motion. Only the city ribbon and loading skeletons repeat.
- A style used by more than one page becomes a Common UI component in `shared/ui/` (FE-M01), e.g. `Button`, `Label`.
- A long or repeated class list inside one file goes in a constant at the top (e.g. `INPUT` in `LoginForm`).

## Add a page

Example: the events page, `/events`.

1. **Address:** add the path to `ROUTES` in `src/shared/config/routes.js`. If it has an id in it, add a link builder too (`toEvent(eventId)`).
2. **Module:** build the screen in `src/modules/<feature>/`: `ui/` shows it, `hooks/` keeps its state, `services/` calls the backend. Export the
   component in the module's `index.js` (`EventList`). A new feature gets a new folder with the same parts.
3. **Backend call:** add its path to `src/shared/config/apiPaths.js`, and a mock to the module's file in `src/mocks/handlers/`.
4. **Page:** a thin file in `src/pages/` that puts the components together (`EventsPage.jsx`), exported in `src/pages/index.js`.
5. **Route:** add it to `src/app/routeConfig.jsx`: inside `RequireSignedIn` when the customer must be signed in, inside `RequireAdmin` for an admin
   page. `handle.layout` picks the header.
6. **Menu:** a link in `src/app/layout/Headers.jsx`, if it belongs there.
7. **Check:** a test next to the component, then `npm test`, `npm run lint` and `npm run build`. Look at it on a phone size and on desktop.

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
- New endpoints: add the path to `shared/config/apiPaths.js`, and a mock (with a test) to the module's file in `src/mocks/handlers/`. A new file is added to the list in `src/mocks/handlers.js`.

The login is the worked example of the full chain: `pages/LoginPage` → `LoginForm` (UI) → `useLogin` (hook) →
`authService` (service).
