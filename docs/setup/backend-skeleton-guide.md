# The backend skeleton, explained

Card #26. This explains how the Customer Portal backend is put together and why, so you can add your
module's endpoints and explain the design in the M2 interview. For the short rules and commands, see
[backend/README.md](../../backend/README.md). For Docker and the data stores, see
[docker-guide.md](docker-guide.md).

**In one sentence:** one Spring Boot app split into the six modules of the M1 container diagram; each module has
controller → internal API → service → repository layers with DTOs at the edge, and an `api/` package as its only
door for other modules; one shared handler gives every error the same shape; Flyway owns the
tables and Hibernate only checks them; two Redis connections (one per job) and an S3 client for avatars, all
visible on `/actuator/health`.

---

## 1. The folder at a glance

```
backend/
├─ pom.xml                  the dependency list (Maven reads it)
├─ mvnw, mvnw.cmd, .mvn/    Maven wrapper: downloads Maven for you, nothing to install
├─ README.md                how to run it + the rules, short
└─ src/
   ├─ main/
   │  ├─ java/com/roomscanner/cp/
   │  │  ├─ CpBackendApplication.java     the start point (main method)
   │  │  ├─ account/  search/  bookingpayment/  premium/  eventnotification/  review/
   │  │  │   └─ api/  controller/  service/  repository/  dto/   ← the same 5 in every module
   │  │  └─ shared/
   │  │      ├─ error/    the one error format
   │  │      └─ config/   Redis + object-store connections
   │  └─ resources/
   │     ├─ application.yml                    settings (DB address, ports, passwords)
   │     └─ db/migration/core/V…__….sql        Flyway: the SQL that creates tables
   └─ test/java/com/roomscanner/cp/            tests, in the same packages as the code
```

| Tool | Version | What it does for us |
|---|---|---|
| Java | 25 | the language and runtime |
| Spring Boot | 4.2 | web server, dependency injection, config, health |
| Maven (wrapper) | 3.10 | downloads libraries, compiles, runs tests (`./mvnw verify`) |
| PostgreSQL + Spring Data JPA (Hibernate) | 17 | the core database, accessed through repositories |
| Flyway | (managed by Spring Boot) | creates and updates tables from SQL files |
| Spring Data Redis (Lettuce) | (managed) | auth Redis and cache Redis |
| AWS SDK S3 | 2.60 | avatars in RustFS (S3-compatible) |
| Testcontainers | (managed) | a throwaway Postgres in Docker for tests |

---

## 2. A modular monolith: one app, separate modules

There is **one** application, one `java -jar`. Inside it the code is split into **modules** that match the
M1 BE container diagram (`CP-backend-container.md` §2.2). The package names are fixed: don't add a module or rename
one without changing card #26 and the diagram first.

| Package | Module |
|---|---|
| `account` | registration, activation, login/logout, Google sign-in, profile, avatar |
| `search` | accommodation search and room lists (asks the Provider Portal) |
| `bookingpayment` | orders, quotes, Stripe payments, booking commands, cancellations |
| `premium` | the USD 100 yearly membership, entitlement, expiry |
| `eventnotification` | **Events & notifications** (one M1 module, two owners): regional events, favourites and the 2-month reminder (Edward, classes named `Event…`); the inbox, live WebSocket push and emails (Nhật Anh, classes named `Notification…`) |
| `review` | reviews, the review shards, rating statistics |
| `shared` | code every module uses: error format, connections. **No business rules.** |

**Why not microservices?** The scope we locked is BE Medium. One app is much simpler to run, test and deploy,
and the module packages still keep each person's code separate. If asked: *a monolith on the outside, modules
on the inside.*

**The boundary rule:** a module calls another module only through that module's **public interface**, with
**DTOs**. Never its service class, its repository or its entities.

Each module's **`api/`** package holds its public interface(s) and the DTOs they use. It is the only part of a
module that another module may import. The service implements the interface; everything else stays private.

> Example: a booking quote needs the customer's membership tier. Booking & payment depends on `PremiumApi`
> (designed in #34) and gets a value back; it never reads the `premium_subscription` table, and it never names
> the class that implements `PremiumApi`. The Premium rules live in exactly one place, and Premium can change
> its insides without breaking Booking.

```java
// premium/api/PremiumApi.java: the door other modules use
public interface PremiumApi {
    MembershipTier tierOf(UUID customerId);          // MembershipTier lives in premium/api too
}

// premium/service/PremiumService.java: implements it; no other module names this class
@Service
class PremiumService implements PremiumApi { ... }

// bookingpayment/service/QuoteService.java: depends on the interface only
@Service
class QuoteService {
    private final PremiumApi premium;                 // Spring injects PremiumService here
    QuoteService(PremiumApi premium) { this.premium = premium; }
    ... premium.tierOf(customerId) ...
}
```

**Which interface lives where** (from the Sprint 2 design cards):

| Module package | `api/` holds | Card |
|---|---|---|
| `bookingpayment.api` | `BookingPaymentApi` | #33 |
| `premium.api` | `PremiumApi` | #34 |
| `eventnotification.api` | `EventApi` (#34), `NotificationApi`, `NotificationPusher` (#35) | #34, #35 |
| `review.api` | `RatingReadApi`, `BookingReviewReadApi` | #36 |

**Inside a module** the controller doesn't name the service class either: it calls the module's **internal API**,
an interface in `service/` that the service implements (M1 BE design §2.2, "internal vs external"). So a
service usually implements two interfaces: the internal one for its own controllers, the `api/` one for other
modules. The worked example below shows the internal one (`CountryController` → `CountryInternalApi` ←
`CountryService`).

---

## 3. The layers inside every module

Every request goes down through the layers and the answer comes back up:

```
Browser ──HTTP──▶ controller ──▶ internal API ──▶ service ──▶ repository ──▶ PostgreSQL
                      ◀── DTO ◀───────  DTO  ◀───────── entity ◀──
```

| Layer | Its job | Must not |
|---|---|---|
| **controller** | Turn an HTTP request into **one** internal API call; return a DTO | contain rules, touch repositories, name a service class |
| **service** | The **internal API** interface(s), and the `@Service` classes that implement them (and the `api/` interface): **the rules** and the transaction (`@Transactional`); entities → DTOs | know about HTTP |
| **repository** | Read and write this module's tables (Spring Data writes the SQL from the method name) | be used by another module |
| **dto** | Java `record`s with the exact JSON shape from the API contract | contain logic |
| **api** | The interface(s) other modules call, plus the DTOs they use | depend on this module's other packages' classes |

**Entities** (like `Country`) are the Java mirror of a table row. They live in `repository` and **never leave
the module**: controllers return DTOs. Two reasons:
- the API shape stays as the contract says even if a table changes;
- internal columns (password hashes, internal ids) can't leak into a response by accident.

---

## 4. One request, step by step: `GET /countries`

The skeleton has one real endpoint from the contract (§1, CP-REG-S04) so everyone has a working example to copy.

1. The frontend calls `/api/countries`. Vite's dev proxy removes `/api` and forwards to
   `http://localhost:8080/countries`. **So backend paths are written exactly as in the contract.**
2. Spring finds `@GetMapping("/countries")` in
   [CountryController](../../backend/src/main/java/com/roomscanner/cp/account/controller/CountryController.java).
3. The controller calls `countries.listCountries()` on
   [CountryInternalApi](../../backend/src/main/java/com/roomscanner/cp/account/service/CountryInternalApi.java), an
   interface. That's all it does.
4. Spring passes in [CountryService](../../backend/src/main/java/com/roomscanner/cp/account/service/CountryService.java), the class that implements
   it. It opens a read-only transaction and asks the repository.
5. [CountryRepository](../../backend/src/main/java/com/roomscanner/cp/account/repository/CountryRepository.java)
   has one method, `findAllByOrderByNameAsc()`. From the name alone Spring Data runs
   `SELECT country_code, name FROM country ORDER BY name`, and Hibernate turns each row into a `Country`.
6. The service maps each `Country` to a `CountryResponse(code, name)` and wraps them in a
   `CountryListResponse`.
7. Spring turns the record into JSON:
   ```json
   { "countries": [ { "code": "AU", "name": "Australia" }, { "code": "VN", "name": "Vietnam" } ] }
   ```

**Who creates these objects?** You never write `new CountryService(...)`. At startup Spring creates one of each
class marked `@RestController`, `@Service` or repository, and passes them into each other's constructors.
That's **dependency injection**: a class just asks for what it needs in its constructor. When it asks for an
interface (`CountryInternalApi`), Spring gives it the one class that implements it (`CountryService`).

---

## 5. `shared/`: what every module reuses

### 5.1 One error format (`shared/error/`)

The contract says every 4xx/5xx has this body (for clients that accept JSON, which our frontend and PP do;
a request asking only for another type, e.g. `Accept: text/plain`, gets Spring's `406` with no body):

```json
{ "code": "DUPLICATE_EMAIL", "message": "This email is already registered.", "details": [] }
```

| Class | Role |
|---|---|
| `ErrorResponse` | that JSON shape, as a record |
| `ApiException` | what **your service throws** when a rule is broken |
| `ApiExceptionHandler` | catches every exception from every controller and writes the JSON |

In your service:

```java
throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_EMAIL", "This email is already registered.");
```

What the handler sends for each case:

| What happened | Response |
|---|---|
| your `ApiException` | its status + its code |
| a `@Valid` request body failed | `400 VALIDATION_FAILED`, with `details` naming each field |
| the JSON couldn't be read | `400 MALFORMED_REQUEST` |
| no such path | `404 NOT_FOUND` |
| wrong HTTP method | `405 METHOD_NOT_ALLOWED`, with the `Allow` header listing the methods that work |
| anything unexpected | `500 INTERNAL_ERROR`; the real cause goes to the server log, **never** to the user |

So: **don't write your own `@ExceptionHandler`, and don't return error maps.** Throw `ApiException` with the code
the contract gives for your endpoint.

**When the client must wait** (423 `ACCOUNT_LOCKED`, login throttling), add the wait as a header; the body stays
the same JSON:

```java
throw new ApiException(HttpStatus.LOCKED, "ACCOUNT_LOCKED", "Too many attempts.").retryAfter(remaining);
```

`retryAfter` sends `Retry-After` in whole seconds, rounded up.

### 5.2 Connections (`shared/config/`)

- **Two Redis servers, two jobs.** Spring Boot can only set up one Redis by itself, so `RedisConfig` builds two:

  | Name | Server | Holds | Lost on restart? |
  |---|---|---|---|
  | `RedisConfig.AUTH` | auth-redis (6379) | revoked tokens, login lockout counters, Google sign-in tickets | **No** (saved to disk) |
  | `RedisConfig.CACHE` | cache-redis (6380) | rating statistics (60 s) | Yes, and that's fine |

  Always ask for the one you need **by name**:
  ```java
  public LoginService(@Qualifier(RedisConfig.AUTH) StringRedisTemplate authRedis) { ... }
  ```
  Each connection gives up after **2 seconds** if its Redis is down, so a dead Redis can't freeze requests.
- **Avatars:** `ObjectStoreConfig` makes an `S3Client`: the normal AWS client pointed at RustFS, with
  path-style URLs. Inject `S3Client` and `ObjectStoreSettings` (for the bucket name).
- **Health:** `ObjectStoreHealthIndicator` adds the object store to `/actuator/health`.

---

## 6. Settings: `application.yml`

```yaml
url: jdbc:postgresql://${CORE_DB_HOST:localhost}:${CORE_DB_PORT:5432}/${CORE_DB_NAME:cp_core}
```

`${NAME:default}` means "the environment variable `NAME` if it's set, otherwise the default". The defaults
equal `infra/.env.example`, so with the docker-compose stack running, the backend starts with no setup.

| Setting | Why it's there |
|---|---|
| `ddl-auto: validate` | Hibernate **never creates tables**. It only checks that the entities match the real tables, and refuses to start if they don't. |
| `open-in-view: false` | The DB connection is released when the service finishes, so no hidden slow queries run while JSON is written. |
| `hibernate.jdbc.time_zone: UTC` | All timestamps are stored in UTC. |
| `management…include: health` | Only `/actuator/health` is public; other actuator endpoints stay off. |
| `show-components: always` | Health lists each store as UP/DOWN, without addresses or passwords. |

---

## 7. Tables: Flyway migrations

Tables are created **only** by SQL files in
[db/migration/core/](../../backend/src/main/resources/db/migration/core/). On every start Flyway:

1. reads its own table `flyway_schema_history` to see which files already ran;
2. runs the new files in version order;
3. stores each file's checksum.

Then Hibernate (`validate`) checks the entities against what Flyway built.

**Rules:**
- **File name:** `V<yyyyMMddHHmm>__<module>_<what>.sql`, e.g. `V202612151430__eventnotification_notification.sql`.
  A timestamp means two people on different branches never pick the same version. If both of you wrote `V2`,
  the second merge would break.
- **Never edit a migration after it's merged to `dev`.** Flyway sees the checksum changed and stops. Write a new
  migration that alters the table instead.
- Names and types come from the data dictionary (`docs/diagram/m2_diagram/ERD docs/CP-data-dictionary.md`).
- For a `char(n)` column, add `@JdbcTypeCode(SqlTypes.CHAR)` on the entity field (see `Country`). Without it
  Hibernate expects `varchar` and the app won't start. The skeleton hit exactly this.
- Test and demo rows are **not** migrations. They belong to the seed-data loader (#30).
- The **review shards** are separate databases. The review module opens them from the `review_shard` table
  (BE-M07), so they aren't in `application.yml`.

---

## 8. Health: is everything connected?

http://localhost:8080/actuator/health:

```json
{ "status": "UP",
  "components": {
    "db": { "status": "UP" },
    "redis": { "status": "UP", "components": {
        "authRedisConnectionFactory": { "status": "UP" },
        "cacheRedisConnectionFactory": { "status": "UP" } } },
    "objectStore": { "status": "UP" }, "...": "..." } }
```

If any store is down, that part says `DOWN`, the whole status is `DOWN`, and the HTTP code is **503**. When
that happens, run `docker compose ps` in `infra/` to see which container isn't running.

---

## 9. Tests: two kinds

| Test | What it starts | Time | Use it for |
|---|---|---|---|
| [CountryControllerTest](../../backend/src/test/java/com/roomscanner/cp/account/controller/CountryControllerTest.java) (`@WebMvcTest`) | only the controller + error handler; the service is a **mock** | ~3 s, no DB | JSON shape, status codes, error format |
| [CpBackendApplicationTests](../../backend/src/test/java/com/roomscanner/cp/CpBackendApplicationTests.java) (`@SpringBootTest`) | the **whole app** + a throwaway Postgres 17 in Docker (Testcontainers) | ~10 s | everything fits: Flyway runs, entities match, a real request goes through every layer |

- `./mvnw verify` runs both. CI runs the same command on every PR touching `backend/`, so a red test blocks the
  merge.
- Docker must be running for the full-app test (GitHub's CI machines have it).
- `TestCpBackendApplication` (in `src/test`) runs the app on a throwaway Postgres when you don't want to start the
  compose stack.

---

## 10. Adding your feature: a walk-through

Example: `GET /notifications` in the `eventnotification` module (Nhật Anh's part).

1. **Table:** `db/migration/core/V2026…__eventnotification_notification.sql` with `CREATE TABLE notification (...)`,
   copied from the data dictionary.
2. **Entity + repository:** `eventnotification/repository/Notification.java` and `NotificationRepository.java`.
3. **DTOs:** records in `eventnotification/dto/` with the contract's field names.
4. **Internal API + service:** `eventnotification/service/NotificationInternalApi.java` (the interface) and
   `NotificationService.java` implementing it: the rules (e.g. a customer sees only their own),
   `@Transactional`, entity → DTO.
5. **Controller:** `eventnotification/controller/NotificationController.java` with
   `@GetMapping("/notifications")`, calling one `NotificationInternalApi` method.
6. **Errors:** throw `ApiException` with the contract's codes.
7. **Other modules need it?** Add the method to `eventnotification/api/NotificationApi.java` (with its DTOs in
   `api/`) and implement it in the service. Never let them import `service/` or `repository/`.
8. **Tests:** copy the two country tests: one web test, plus a case in a full-app test if you touch the DB.
9. **Check:** `./mvnw verify` locally, then run the app and call your endpoint.

Nothing in `shared/` or another module needs to change. If you think it does, ask Tài first.

---

## 11. Check yourself

Useful before the M2 interview:

1. Why does the controller return `CountryListResponse` and not a list of `Country` entities?
2. Booking needs to know if a customer is Premium. Which class does it call, and which must it never touch?
3. What happens on startup if you edit a migration that already ran?
4. Why is the migration named with a timestamp instead of `V2`, `V3`, …?
5. Your service finds the email is already taken. What do you write, and what JSON does the frontend get?
6. Why are there two Redis connections, and which one would you use for a login lockout counter?
7. `/actuator/health` returns 503. What do you check first?
