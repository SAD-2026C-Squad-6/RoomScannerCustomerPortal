# Docker for the Customer Portal: install to running stack

Cards #28 and #81. This guide gets Docker Desktop working on your laptop and explains
[infra/docker-compose.yml](../../infra/docker-compose.yml) line by line, so you can start, check,
reset and explain the local application stack.

**Short version, once Docker Desktop is installed:**

```bash
cd infra
cp .env.example .env        # first time only
docker compose up -d --build --wait
docker compose ps -a        # eight healthy services, object-store-init exited (0)
```

---

## 1. What Docker solves

The backend needs 6 servers: 3 PostgreSQL databases, 2 Redis instances and 1 file store.
Without Docker, every teammate would install and configure all of them on Windows, with different
versions, ports and passwords, and get "it works on my machine" problems.

With Docker, each server runs in a **container**: a small isolated Linux box holding the program
and everything it needs. Everyone runs the **same boxes from the same file**, so one command gives
everyone the same setup.

| Word | Meaning | Our example |
|---|---|---|
| **Image** | A read-only template, like an installer: the program plus its Linux files | `postgres:17-alpine` |
| **Container** | A running copy of an image. Several can run from one image. | `core-db`, `review-shard-1`, `review-shard-2` all come from `postgres:17-alpine` |
| **Volume** | Storage outside the container, so data survives when the container is removed | `core-db-data` |
| **Registry** | The website images are downloaded from | **Docker Hub** (`hub.docker.com`); no account needed for public images |

---

## 2. Install Docker Desktop (Windows 10/11)

### 2.1 Why it needs WSL 2

Containers are **Linux** programs and Windows can't run them directly, so there is a stack
underneath:

```
Our containers (Postgres, Redis, RustFS)
        ↑ run inside
Docker Engine (a Linux program)
        ↑ runs inside
docker-desktop   ← a small Linux VM that Docker Desktop creates in WSL 2
        ↑ runs on
WSL 2 (Windows Subsystem for Linux, a real Linux kernel)
        ↑ needs
"Virtual Machine Platform" Windows feature + CPU virtualization turned on in the BIOS
        ↑
Windows
```

If any layer is missing, Docker Desktop's engine doesn't start. Section 2.4 maps each error to
the missing layer.

### 2.2 Steps

1. **Check virtualization is on.** Task Manager → Performance → CPU → "Virtualization: Enabled".
   If it says Disabled, turn on Intel VT-x / AMD SVM in the BIOS.
2. **Install WSL 2.** In PowerShell **as Administrator**:
   ```powershell
   wsl --install --no-distribution
   ```
   This also turns on Virtual Machine Platform. You don't need Ubuntu or any other distro for Docker.
3. **Restart the PC.** Use a full **Restart**, not shut down and power on. Windows features only
   switch on after a restart; skipping this is the most common reason Docker won't start.
4. **Check WSL:** `wsl --status` should show no error. If it still complains, run `wsl --update`.
5. **Download Docker Desktop** from https://www.docker.com/products/docker-desktop/ and run the
   installer. Keep **"Use WSL 2 instead of Hyper-V"** ticked.
6. **Open Docker Desktop.** Accept the terms. Signing in is **optional**; you can skip it.
7. **Settings (gear icon) → General:** make sure **"Use the WSL 2 based engine"** is ticked.
   Optionally tick **"Start Docker Desktop when you sign in"** so you don't have to open it each time.
8. Wait until the bottom-left shows **"Engine running"** in green. The first start sets up the
   `docker-desktop` WSL distro and can take a few minutes.
9. **Check from a terminal** (PowerShell or Git Bash):
   ```bash
   docker version          # shows both Client and Server
   docker compose version  # Compose v2
   ```

macOS: install Docker Desktop for Mac (Apple chip or Intel build) from the same page; there is no
WSL step. Everything from section 3 on is the same.

### 2.3 Daily use

You never need to open Ubuntu or type anything inside WSL. Docker Desktop uses WSL in the
background, and you run `docker` from your normal terminal.

The `docker` command sends instructions to the engine inside the VM. The Docker Desktop window
shows the same containers:
- **Containers** → the **roomscanner-cp** group → click a container for its **Logs**,
  **Inspect** (settings), **Exec** (a terminal inside it) and **Stats** (CPU, memory).
- **Volumes:** where each store keeps its data (`roomscanner-cp_core-db-data`, …).
- **Images:** what has been downloaded. Delete old ones here to free disk space.

### 2.4 When Docker Desktop won't start

| What you see | Missing layer | Fix |
|---|---|---|
| `docker` answers **"500 Internal Server Error"**, or the engine says **Starting** forever | The engine can't start because a layer below it isn't working | Wait 2–3 minutes. Then quit from the tray icon (right-click → Quit Docker Desktop) and open it again. |
| **`HCS_E_HYPERV_NOT_INSTALLED`**, or WSL says it isn't installed | Virtual Machine Platform is off | `wsl --install --no-distribution` as Administrator, then **restart** |
| Same error **after** running that | Windows hasn't restarted since | Start → Power → **Restart** |
| Still failing after a restart | The features didn't switch on | As Administrator: `dism.exe /online /enable-feature /featurename:VirtualMachinePlatform /all /norestart` and `dism.exe /online /enable-feature /featurename:Microsoft-Windows-Subsystem-Linux /all /norestart`, then restart again |
| "Virtualization not enabled" | CPU virtualization is off in the BIOS | Turn on Intel VT-x / AMD SVM in the BIOS |
| Engine **Stopped** for no clear reason | WSL is stuck | Quit Docker Desktop, run `wsl --update` then `wsl --shutdown` in PowerShell, open Docker Desktop again. Last resort: Settings → Troubleshoot (bug icon) → Restart, then "Reset to factory defaults". |

Healthy sign: `wsl -l -v` lists **`docker-desktop  Running  2`**.

---

## 3. Start the Customer Portal

From the repo root:

```bash
cd infra
cp .env.example .env        # first time only
docker compose up -d        # -d = run in the background
```

The first run builds both apps and downloads images, Maven dependencies and npm packages. Allow several minutes. Use `docker compose up -d --build --wait` after changing code or switching branches. An existing image is reused on a plain `up`.

**Check them:**
- **Terminal:** `docker compose ps -a`. Eight services should say **(healthy)**.
  `object-store-init` shows **Exited (0)**. That's normal: it created the bucket and stopped.
- Open http://localhost:5173/ and refresh a route such as `/payment/result`. The React app should load.
- Check http://localhost:8080/actuator/health for `UP`. Compare http://localhost:5173/api/countries
  with http://localhost:8080/countries. Both should return the same JSON: all 249 countries.
  The production bundle uses the real backend. Screens awaiting their APIs may still return errors.
- Follow startup failures with `docker compose logs --tail 80 backend frontend object-store-init`.
  If downloads fail, check network access to the registries and rerun the build.
- **RustFS web console:** http://localhost:9001/rustfs/console/, signed in with the
  `S3_ACCESS_KEY` / `S3_SECRET_KEY` from your `.env`. You should see the `avatars` bucket.

**Connect to a database** from DBeaver, pgAdmin or IntelliJ's Database tab: host `localhost`,
port `5432`, database `cp_core`, user `cp`, password from `.env` (`CORE_DB_PASSWORD`). For the
review shards use port `5433` or `5434` with database `cp_review`.

**"port is already allocated"** means something else on your laptop uses that port, for example a
Postgres installed on Windows using 5432. Change the port in **your `.env`** (e.g.
`CORE_DB_PORT=5442`) and run `docker compose up -d` again. Don't change `.env.example` for this.
Published ports only change access from the host. If running Java separately, give it the same new value as an
environment variable too (e.g. `CORE_DB_PORT=5442`, or `S3_ENDPOINT=http://localhost:9010` after
changing `S3_API_PORT`). See `backend/README.md` for the variable names.

---

## 4. Why Compose

Without Compose, starting one database looks like this:

```bash
docker run -d --name core-db -e POSTGRES_PASSWORD=... -p 5432:5432 \
  -v core-db-data:/var/lib/postgresql/data postgres:17-alpine
```

Compose builds the two application images, starts the six data stores and runs the bucket setup job.
The same file describes the startup order for every developer.

---

## 5. The compose file, part by part

### Top: the project name

```yaml
name: roomscanner-cp
services:
```

- `name` groups everything. That's why Docker Desktop shows a **roomscanner-cp** group and the
  containers are named `roomscanner-cp-core-db-1`.
- `services:` lists the containers, one entry each.

### A database: `core-db`

```yaml
core-db:
  image: postgres:17-alpine
```

**`image`** says which template to run: `postgres` is the name and `17-alpine` the **tag**
(version). We pin **17** so everyone gets the same major version. **alpine** is a tiny Linux base,
so the download is smaller.

```yaml
  environment:
    POSTGRES_DB: ${CORE_DB_NAME}
    POSTGRES_USER: ${CORE_DB_USER}
    POSTGRES_PASSWORD: ${CORE_DB_PASSWORD}
```

- **`environment`** passes settings into the container. The Postgres image reads these three on
  its first start and creates that database, user and password.
- `${CORE_DB_NAME}` is filled in from the **`.env` file** (section 6), so no password is written
  in the compose file.

```yaml
  ports:
    - "127.0.0.1:${CORE_DB_PORT}:5432"
```

- **`ports`** opens a door from your laptop into the box, written **`laptop:container`**.
- **`127.0.0.1:`** in front keeps that door **on your laptop only**. Without it, other devices on the
  same Wi-Fi could reach the databases with the example passwords. Every port in the file has it.
  Postgres always listens on 5432 inside; we expose it on `CORE_DB_PORT` outside.
- That's why the shards use `5433:5432` and `5434:5432`: inside each box Postgres is on 5432, but
  outside they need different numbers, because two programs can't share one laptop port.

```yaml
  volumes:
    - core-db-data:/var/lib/postgresql/data
```

**`volumes`** connects the named volume `core-db-data` to the folder where Postgres keeps its
files. Without it, removing the container would delete the database. With it, the data survives
`docker compose down` and is only wiped by `down -v`. The `volumes:` list at the bottom of the file
declares these names.

```yaml
  healthcheck:
    test: ["CMD-SHELL", "pg_isready -U $${POSTGRES_USER} -d $${POSTGRES_DB}"]
    interval: 5s
    timeout: 3s
    retries: 10
```

- **"Started" isn't "ready".** Postgres needs a few seconds to set up. The **healthcheck** runs
  `pg_isready` every 5 seconds; when it succeeds the container shows **(healthy)**.
- **`$$`** means "a real `$`". A single `${...}` is filled in by Compose from `.env`.
  `$${POSTGRES_USER}` reaches the container as `${POSTGRES_USER}`, so the shell inside reads the
  container's own variable.

### The two review shards

The same as `core-db`, with their own database name (`cp_review`), port (5433 / 5434) and
volume. They are 3 separate Postgres servers on purpose: reviews are split by `provider_id` across
two shards (BE-M07).

### The two Redis instances: same image, different jobs

```yaml
auth-redis:
  command: ["redis-server", "--appendonly", "yes", "--requirepass", "${AUTH_REDIS_PASSWORD}"]
```

- **`command`** replaces the program's default start options.
- **`--appendonly yes`** writes every change to disk (in the `auth-redis-data` volume). Auth Redis
  holds **revoked tokens** and **login lockout counters**. If it restarted empty, a logged-out
  token would work again, which is a security hole. So it must survive restarts.
- **`--requirepass`** sets a password. Without it, Redis answers `NOAUTH`.

```yaml
cache-redis:
  command: ["redis-server", "--save", "", "--appendonly", "no",
            "--maxmemory", "128mb", "--maxmemory-policy", "allkeys-lru", ...]
```

- The rating cache is **disposable**: if it's lost, we recompute it. So there is **no disk saving**
  (`--save ""`, `--appendonly no`) and **no volume**.
- **`--maxmemory 128mb` + `allkeys-lru`:** when memory is full, Redis drops the least-recently-used
  keys instead of failing.

The same image with different settings fits each job. This is the dedicated Auth Redis from our BE
container diagram.

### The file store: `object-store` (RustFS)

```yaml
object-store:
  image: rustfs/rustfs:1.0.7
  environment:
    RUSTFS_ACCESS_KEY: ${S3_ACCESS_KEY}
    RUSTFS_SECRET_KEY: ${S3_SECRET_KEY}
    RUSTFS_ADDRESS: ":9000"
    RUSTFS_CONSOLE_ENABLE: "true"
    RUSTFS_CONSOLE_ADDRESS: ":9001"
  ports: ["127.0.0.1:${S3_API_PORT}:9000", "127.0.0.1:${S3_CONSOLE_PORT}:9001"]
  healthcheck:
    test: ["CMD-SHELL", "curl -fsS http://localhost:9000/health/ready || exit 1"]
```

- It stores avatar images and speaks the **S3 protocol** (the one Amazon S3 uses), so the backend
  uses the normal AWS S3 library.
- **Port 9000** is the S3 API the backend talks to. **Port 9001** is the web console.
- **Access key / secret key** are S3's username and password.
- **Pinned version (`1.0.7`), not `latest`:** the health check uses RustFS's `/health/ready`, which
  answers 200 only when it is ready. A pinned version keeps that behaviour on a new pull, so the
  bucket job never starts too early.
- **Why not MinIO?** The card first said MinIO, but MinIO stopped publishing free Docker images in
  2026. Our design only needs "S3-compatible storage", so RustFS replaces it without any code change.
- To learn how to configure any image, read its Docker Hub page or run it with `--help`. That's
  where these variable names came from.

### The one-off job: `object-store-init`

```yaml
object-store-init:
  image: amazon/aws-cli:latest
  depends_on:
    object-store:
      condition: service_healthy
  entrypoint: ["sh", "-c"]
  command:
    - >
      aws configure set default.s3.addressing_style path &&
      (aws ... s3api head-bucket --bucket "$$S3_AVATAR_BUCKET" ||
       aws ... s3 mb "s3://$$S3_AVATAR_BUCKET")
  restart: "no"
```

- RustFS starts empty. This container's only job is to create the `avatars` bucket and **exit**,
  which is why it shows **Exited (0)** (exit code 0 means success).
- **`depends_on` + `service_healthy`:** wait until the store passes its healthcheck first.
- **`head-bucket || mb`:** create the bucket only if it doesn't exist yet, so it's safe on every `up`.
- **`http://object-store:9000`:** inside Compose, **containers reach each other by service name**.
  Compose puts them on one private network (`roomscanner-cp_default`) where `object-store` works as
  a hostname. From your laptop you use `localhost:9000` instead.
- **`addressing_style path`:** URLs look like `object-store:9000/avatars/...` rather than
  `avatars.object-store:9000`, because a local server has no wildcard domain. The Java backend needs
  the same setting (`forcePathStyle(true)`).
- **`restart: "no"`:** it's a one-time job, so don't restart it after it exits.

### Kafka: only when you ask for it

The backend uses a partner stub, so the normal `docker compose up` starts no Kafka. For work on the link to the
Provider Portal, set `CP_KAFKA_ENABLED=true` in `infra/.env` and start the local broker with
`docker compose --profile kafka up -d`. The joint test and the demo use Team 11's broker instead, over Tailscale (#38); its settings are in
[.env.example](../../infra/.env.example), and a certificate for `SASL_SSL` goes into
[infra/certs](../../infra/certs/README.md).

For the joint test and the demo, one file switches everything on, with test data: see [the full setup](full-stack.md).

### The fake Provider Portal (#118)

Team 11's broker is only reachable at the joint test, so a fake Provider Portal answers CP on the local broker
with fixed data: `tools/fake-pp/`, its own small Spring Boot app that never ships in CP's jar. It proves our code follows
the contract, not that it works with Team 11.

To let the backend use it, put these two lines in `infra/.env` (without them it keeps using its stub and never
asks the fake):

```bash
CP_KAFKA_ENABLED=true
CP_PARTNER_CLIENT=kafka
```

```bash
docker compose --profile fake-pp up -d --build   # local broker + its topics + the fake; --build after each pull
docker compose logs -f fake-pp                   # one line per request: operation, messageId, new or repeat
curl http://127.0.0.1:8099/fake/state           # the modes and what it has saved
```

- **What it answers:** `catalogue.cities.list`, `catalogue.search`, `catalogue.provider.get`,
  `booking.quote.create`, `booking.create`, `booking.cancel` and `booking.eligibility.get`, with the providers and
  room ids of the backend stub, prices in US cents. `event.favorited` gets its `event.notification` on `cp.events`
  (keyed by the event: the two best-rated providers of the city, with their cheapest room).
- **The seeded bookings:** it already has CP's test-data orders (`bkg_seed_b04` … `bkg_seed_b46`, plan §8), dated
  from the day D that CP's test data was loaded. If you start the fake on a later day, put CP's D in `infra/.env`:
  `FAKE_PP_SEED_DATE=` the result of
  `docker compose exec core-db psql -U cp -d cp_core -tAc "SELECT check_in - 45 FROM booking_order WHERE quote_id = 'qte_seed_b07'"`.
  The control page shows the D in use (`/fake/state`) and one booking (`/fake/bookings/bkg_seed_b07`).
- **A refused booking:** `POST /fake/mode?createError=not-found` (or `invalid-request`) refuses the next
  `booking.create` only. `room b0000000-0000-4000-8000-000000000099` has one room, so booking it twice for the same
  nights gives `INSUFFICIENT_AVAILABILITY`.
- **Repeats:** the reply to a change (quote, booking, cancel) is saved before it is sent. The same request again gets
  the same reply (a resent quote keeps its `quoteId`); the same `messageId` with another body gets `INVALID_REQUEST`.
  Reads (cities, search, rooms, the review check) are answered again from the current state.
- **Errors name the field:** every `INVALID_REQUEST` has `details: [{"field": …, "issue": …}]`, and an unknown room
  type, amenity or provider type is refused.
- **Misbehaving on purpose:** `curl -X POST "http://127.0.0.1:8099/fake/mode?reply=slow"`. `reply` is `normal`,
  `slow` (7 s, past CP's 5 s wait), `silent`, `drop-first` (answers only the resend) or `lose-first-reply`;
  also `replyTwice=true` and `emptyResults=on`. At start-up: `FAKE_PP_REPLY` and friends in `infra/.env`.
- **CP reads outcomes and return payouts once PR #152 is merged.** Until then a paid booking keeps waiting for approval, and
  the fake keeps sending. `event.notification` is read since #132: a due favourite (Premium customer) gets its notice a few seconds later.
- **What it sends by itself (#119):** 10 s after `booking.create` the receptionist confirms (`booking.outcome`,
  version 2). With `?receptionist=reject` it cancels instead, and the return payout follows on `payout.status`
  (PENDING, then SUCCEEDED 5 s later; `?payout=fail` makes it FAILED). A customer's cancel and a refused paid order
  (`createError`, sold out, expired quote) get their outcome and payouts too. Every outcome keyed by `cpOrderId` is
  sent again with the same `messageId` until CP answers on `cp.responses` (5 s, then 1 / 3 / 9 s, then every 60 s
  for an hour); `/fake/state` lists the ones still waiting, the ones CP refused (`refused`, with its error, for
  example `NOT_FOUND` for an order CP doesn't have; these are not sent again) and the last 50 messages.
- **Tests by hand:** with `?receptionist=manual`, `POST /fake/bookings/{bookingRef}/confirm` or `/reject`.
  `POST /fake/outcomes/{outcomeId}/resend` (CP must answer `duplicate: true`),
  `/fake/outcomes/{cpOrderId}/old-version?part=booking` (or `payout`: CP must ignore it) and
  `/fake/outcomes/{cpOrderId}/out-of-order` (a confirmed booking: payout v4 first, then the cancellation v3, only if CP recorded the payout).
- **Rating requests to CP:** `POST "/fake/rating-stats?providerId=a0000000-0000-4000-8000-000000000001&commentsLimit=5&allPages=true"`
  or `?count=50` for 50 providers at once (overall only). CP's reply shows in `/fake/state` under `ratingRequests`.
- **Only the local broker:** it stops at start-up with any other broker address (also one set only for the consumer,
  the producer or in `spring.kafka.properties`), any Kafka login setting or the
  consumer groups `sea-cp` / `sea-pp`.
- **Its memory is lost on restart.** Restart the fake only together with a fresh broker (plan
  [39-fake-pp-responder-plan.md](../plans/infra/39-fake-pp-responder-plan.md) §1.2); restarting the CP backend is fine.

---

## 6. The `.env` file and why there are two

- **[infra/.env.example](../../infra/.env.example)** is committed: the template with safe,
  local-only development values.
- **`infra/.env`** is your own copy (`cp .env.example .env`). Compose reads it automatically from
  the same folder and fills every `${...}`.
- `.env` is **git-ignored** ([infra/.gitignore](../../infra/.gitignore)). Real secrets (Stripe,
  Google, Kafka credentials) will go there later and must never reach GitHub. You can also change
  your own ports there without touching the shared file.

---

## 7. How requests reach the backend

The frontend image builds with Node 22 and serves the Vite bundle through nginx. Browser calls use
the same origin. nginx strips `/api` from `/api/countries` and keeps `/ws/` on socket upgrades.
The SPA fallback serves `index.html` on browser reloads. Configure `FRONTEND_PORT` (default 5173)
and `BACKEND_PORT` (8080) in `infra/.env` if either host port is busy. Keep credentials out of Vite.

The backend image uses the Maven wrapper under JDK 25 and runs only the packaged JAR on a JRE 25.
Run `./mvnw -B verify` in `backend/` separately to exercise Testcontainers. The image build skips tests.
Spring Boot waits for the core database, both Redis services and the successful bucket setup.
Flyway runs at startup. nginx waits for `/actuator/health` to succeed.

Inside the network, Spring uses `core-db:5432`, `auth-redis:6379`, `cache-redis:6379` and
`http://object-store:9000`. Credentials come from the Compose environment. The backend uses the
default Spring profile. The loopback-only fake customer stays off. This stack is for local development.

For host development, run `docker compose stop frontend backend`, then
`docker compose up -d core-db review-shard-1 review-shard-2 auth-redis cache-redis object-store-init`.
Run Java and Vite locally using their READMEs. Use these published defaults from the host.

| Store | Connection |
|---|---|
| Core DB | `jdbc:postgresql://localhost:5432/cp_core`, user `cp` |
| Review shards | `localhost:5433/cp_review` and `localhost:5434/cp_review` |
| Auth Redis | `localhost:6379` + `AUTH_REDIS_PASSWORD` |
| Cache Redis | `localhost:6380` + `CACHE_REDIS_PASSWORD` |
| RustFS | `http://localhost:9000`, `S3_ACCESS_KEY` / `S3_SECRET_KEY`, bucket `avatars`, path-style |

Rebuild just one app with `docker compose up -d --build backend` or `docker compose up -d --build frontend`.
For a normal restart, `docker compose down` followed by `docker compose up -d --wait` keeps all named volumes.
Only for a disposable local database, `docker compose down -v` deletes **every** volume in this project,
including avatars and sessions. Back up needed data before a reset, then rebuild with the quick start.

---

## 8. Cheat sheet (run inside `infra/`)

| Command | What it does |
|---|---|
| `docker compose up -d` | Create and start everything in the background |
| `docker compose ps` / `ps -a` | Status (`-a` also shows finished jobs like the init) |
| `docker compose logs -f core-db` | Follow one service's logs (Ctrl+C to stop) |
| `docker compose exec core-db psql -U cp -d cp_core` | SQL prompt inside the database (`\q` to quit) |
| `docker compose stop` / `start` | Pause or resume; nothing is deleted |
| `docker compose down` | Remove the containers; **data is kept** in volumes |
| `docker compose down -v` | Remove the containers **and wipe all data** (fresh start) |
| `docker compose --profile fake-pp down` | Like `down`, also for the local Kafka and the fake Provider Portal. Without the profile those two stay. Add `-v` to wipe their data too |
| `docker compose pull` | Download newer versions of the images |
| `docker compose config --quiet` | Validate configuration without printing secrets |

---

## 9. Check yourself

Useful before the M2 interview:

1. Why does `review-shard-1` use `5433:5432` and not `5433:5433`?
2. What would happen to revoked tokens if `auth-redis` had no volume and no `--appendonly`?
3. Why does the init container use `http://object-store:9000`, and when does Spring Boot use `localhost:9000`?
4. What's the difference between `docker compose down` and `docker compose down -v`?
5. Why is `.env` ignored by git but `.env.example` committed?
