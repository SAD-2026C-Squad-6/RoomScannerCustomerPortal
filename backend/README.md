# Customer Portal backend

One Spring Boot application (a modular monolith): Spring Boot 4.2, Java 25, Maven (wrapper included),
PostgreSQL with Flyway, two Redis servers, RustFS (S3-compatible) for avatars. Card #26.

New to the structure? Read [docs/setup/backend-skeleton-guide.md](../docs/setup/backend-skeleton-guide.md) first:
it explains the modules, layers, errors, migrations and tests with a worked example.

## Run the backend on the host

For the full Docker stack run `docker compose up -d --build` in `infra/` after copying the example environment once. To run Java on the host instead, stop any Compose application containers first, then follow these steps.

1. **Start the data stores** (needs Docker Desktop, see [docs/setup/docker-guide.md](../docs/setup/docker-guide.md)):
   ```bash
   cd infra
   cp .env.example .env        # first time only
   docker compose up -d core-db review-shard-1 review-shard-2 auth-redis cache-redis object-store-init
   ```
2. **Make sure Java 25 is used:** `java -version` must say 25. If not, set `JAVA_HOME` to your JDK 25 folder
   for this terminal, e.g. in Git Bash:
   ```bash
   export JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-25.0.2.10-hotspot"   # your JDK 25 path
   export PATH="$JAVA_HOME/bin:$PATH"
   ```
3. **Start the backend:**
   ```bash
   cd ../backend                     # from infra/ (or `cd backend` from the repo root)
   ./mvnw spring-boot:run            # PowerShell: .\mvnw.cmd spring-boot:run · cmd: mvnw.cmd spring-boot:run
   ```
   It listens on http://localhost:8080. Flyway creates or updates the tables on start.
4. **Check it:**
   - http://localhost:8080/actuator/health shows `UP` for `db`, `redis` (auth + cache) and `objectStore`.
     If one is `DOWN`, that store isn't running: check `docker compose ps` in `infra/`.
   - http://localhost:8080/countries returns `{"countries":[...]}` with all 249 countries.

The settings in [application.yml](src/main/resources/application.yml) default to the values in
`infra/.env.example`. If you changed a port in your `infra/.env`, set the same environment variable before
starting the backend (e.g. `CORE_DB_PORT=5442`).

**Without the compose stack:** run `TestCpBackendApplication` (in `src/test/java`) from your IDE. It starts a
throwaway PostgreSQL in Docker for you. Redis and the object store will show `DOWN` in health.

## Start with test data

In the `dev` profile, Flyway also loads the test data in
[src/main/resources/db/seed/core/](src/main/resources/db/seed/core/): accounts, bookings, events, notifications.
The `test-data` profile loads the same data without the rest of `dev`, for the joint test and the demo
([the full setup](../docs/setup/full-stack.md)). Any other profile loads only the tables and the lists that every profile needs: countries, currencies and cities
(migrations `V202612181500__reference_data.sql` and `V202612301200__city_list.sql`).

```bash
SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run
# PowerShell: $env:SPRING_PROFILES_ACTIVE = "dev"; .\mvnw.cmd spring-boot:run
```

- **Accounts:** for example `liv.parker@example.com` (bookings in every state), `premium@example.com`,
  `expired@example.com` and `admin@example.com`. Password: `Str0ng!pass`. The full list, with what each one is for, is in
  the [seed-data plan](../docs/plans/data/32-seed-data-plan.md) §1.
- **In `dev` you are already signed in as `liv.parker@example.com`.** The real login works too: sign in on the login page.
- **Dates count from the day of loading** and get old, and rows that already exist are never updated. To start fresh, run
  `docker compose down -v` and `docker compose up -d` in `infra/`. This deletes all local data.
- **Reviews** are loaded too when the `reviews` profile is also on: 34 reviews on the two review shards
  ([seed/review-shard/](src/main/resources/db/seed/review-shard/)). How to start it: [reviews setup](../docs/setup/reviews.md).
- **Changing a seed file:** give every row a fixed id and end every `INSERT` with `ON CONFLICT DO NOTHING`. Then change the
  numbers in `SeedDataTest` too (`ReviewSeedTest` for the reviews).
- **Cities with the real partner** (`CP_PARTNER_CLIENT=kafka`): the backend also asks PP for its list once at every start, and
  takes over new cities, names and time zones. See the result in the log: look for `CityListFetch`. Without an answer it
  tries 5 times in about 5 minutes and keeps our copy.
- **Adding a country, currency or city:** write a new migration. Never change `V202612181500__reference_data.sql`: Flyway
  refuses to start on a database where an applied migration has changed.

## Try search

Guests may call these three, so no sign-in is needed (#80). Search and room lists come from the partner (PP) stub,
or over Kafka with `CP_PARTNER_CLIENT=kafka` ([below](#try-a-booking-over-kafka)). The stub holds the seed providers, and it
refuses a check-in in the past, so pick dates after today:

```bash
curl http://localhost:8080/cities
curl "http://localhost:8080/search?cityId=AU-SYD&checkIn=2027-03-10&checkOut=2027-03-12&amenities=FREE_WIFI,KITCHEN"
curl "http://localhost:8080/providers/a0000000-0000-4000-8000-000000000004/rooms?cityId=AU-SYD&checkIn=2027-03-10&checkOut=2027-03-12"
```

- **The answer is PP's, unchanged:** same order, same fields, `nextCursor` for the next page (`pageSize` always 20,
  contract §4, may be left out). CP checks only the shape: `cityId`, `checkIn` and `checkOut` are required. The date
  rules are PP's.
- **When PP fails:** no answer within 5 s gives `504 PARTNER_TIMEOUT`; PP's 401 or 5xx gives `502 PARTNER_UNAVAILABLE`;
  the stub never fails like this, so `SearchServiceTest` covers these cases. PP's `INVALID_REQUEST` (e.g. a check-in in
  the past) becomes `400 VALIDATION_FAILED` with PP's message and details; PP's 404 passes through unchanged.
- **Speed limit:** 60 calls a minute per address to these three paths, then `429 SEARCH_RATE_LIMITED` with
  `Retry-After`. To see it, start with a limit of 3 (`CP_SEARCH_GUEST_LIMIT=3 ./mvnw spring-boot:run`, PowerShell:
  `$env:CP_SEARCH_GUEST_LIMIT = "3"`) and call `/cities` four times. Behind nginx (the Docker stack) the
  visitor's own address is counted; an `X-Forwarded-For` header sent straight to the backend is ignored.

## Try a payment

**Without Stripe (the `dev` profile).** Nothing to set up. Payments for bookings and Premium go straight to the result page
and succeed after 3 seconds. Set `CP_PAYMENT_STUB_OUTCOME=FAILED` to see a declined card instead.

**With Stripe's real test page.** Test mode only: no money moves, and the backend refuses to start with a live key.

1. Install the Stripe CLI once: `winget install Stripe.StripeCli`, open a new terminal, then `stripe login`.
2. Leave this running. It passes Stripe's messages to your PC and prints a secret that starts with `whsec_`:
   ```bash
   stripe listen --events checkout.session.completed,checkout.session.expired,payment_intent.payment_failed --forward-to localhost:8080/webhooks/stripe
   ```
3. Start the backend with your own keys (ask Tài for a test key; never commit one):
   ```powershell
   $env:SPRING_PROFILES_ACTIVE = "dev"
   $env:CP_PAYMENT_STUB = "false"
   $env:STRIPE_SECRET_KEY = "sk_test_..."
   $env:STRIPE_WEBHOOK_SECRET = "whsec_..."
   .\mvnw.cmd spring-boot:run
   ```

In the Docker stack, put `STRIPE_SECRET_KEY` and `STRIPE_WEBHOOK_SECRET` in `infra/.env` instead. Without them, payments
answer `502 PAYMENT_GATEWAY_UNAVAILABLE`.

| Test card (any future date, any CVC) | Result |
|---|---|
| `4242 4242 4242 4242` | paid |
| `4000 0000 0000 9995` | declined: insufficient funds |
| `4000 0000 0000 0069` | declined: expired card |
| `4000 0000 0000 0127` | declined: wrong CVC |

A page closes when the 15-minute price hold ends (Premium: 30 minutes). If `stripe listen` was off, the backend asks Stripe
itself at that moment, so a paid booking is still recorded. How it works:
[79-pr2-stripe-plan.md](../docs/plans/backend/79-pr2-stripe-plan.md) §3.

## Try a booking over Kafka

**Without Kafka.** Nothing to set up: our stub answers for the Provider Portal (PP) and plays its receptionist. Book a room and
pay: the booking waits for approval and is confirmed 10 seconds later. Cancel it, and the money is back after 5 more seconds.
`CP_PARTNER_STUB_CONFIRM_AFTER` and `CP_PARTNER_STUB_PAYOUT_AFTER` change the two waits, e.g. `60s`. The stub forgets its
quotes and bookings when the backend stops: pay before you restart it, and don't expect a decision on an older booking.
Cancelling a booking of the seed is refused, which is how you see the "not cancelled" notice. "May this customer review this
booking?" does work for the seed's bookings, because the stub reads our own database for it. It needs the `reviews` profile (`docs/setup/reviews.md`).

If the backend stops right after a payment or a cancel request, before the stub has answered, that order or request keeps
waiting for good: the stub saves no message, so there is nothing to send again and the step for `UNKNOWN` below doesn't help.
Book again. This can't happen with Kafka (below), where the message is saved together with the payment or the request, so the
joint test and the demo always run with Kafka.

**With the local broker.** Our messages really go over Kafka, and the fake Provider Portal answers them
([what it can do](../docs/setup/docker-guide.md#the-fake-provider-portal-118)).

1. Start the data stores, the broker and the fake PP, in `infra/`:
   ```bash
   docker compose --profile fake-pp up -d --build core-db review-shard-1 review-shard-2 auth-redis cache-redis object-store-init fake-pp
   ```
2. Start the backend against it:
   ```powershell
   $env:SPRING_PROFILES_ACTIVE = "dev"
   $env:CP_KAFKA_ENABLED = "true"
   $env:CP_PARTNER_CLIENT = "kafka"
   .\mvnw.cmd spring-boot:run
   ```
3. Watch what we send to PP, in `infra/`:
   ```bash
   docker compose exec kafka-local kafka-console-consumer --bootstrap-server localhost:9092 --topic pp.requests --from-beginning
   ```

A paid booking is sent within a second. Without an answer it is sent again after 6, 3 and 9 seconds, then every minute, 64
times in all, always as the same message. If you killed the backend instead of stopping it with Ctrl+C, it reads answers only
after 45 seconds: Kafka first waits for the old one. While Kafka itself is down, a booking waits and loses no try.

A cancellation goes the same way, as `booking.cancel`. PP's decisions come on `booking.outcome`, the money on `payout.status`,
and we answer both on `cp.responses`. A message that doesn't fit our booking changes nothing: it is set aside in the table
`inbox_message` under the id `set-aside:<messageId>`, with status `QUARANTINED` and the reason in `last_error`, and the log
has an error. If a field was there twice, `payload` has the whole message as it came. A payout that comes before we know its
booking waits there with status `RECEIVED`; the customer sees it once the booking is known.

**When an order becomes `UNKNOWN`,** the customer has paid, but we don't know if PP booked the rooms. The log says so, with the
reason. `kafka_request` shows which of the two happened:

- `FAILED`: PP never answered.
- `REPLIED`: PP answered, but we couldn't use the answer (a wrong version, another payment, not the rooms that were paid, a
  number that isn't a whole number, or no `ok`).
  When we could read it, it is kept in `booking_command.response_snapshot`.

Never reset the database for this: it would lose a paid order. Ask PP first, so that they can repair their side. Then send the
same message once more. It has the same ids, so PP can't book twice, and a good answer settles the order as usual:

```sql
UPDATE kafka_request SET status = 'PENDING', replied_at = NULL, next_retry_at = now(), attempt_count = 63
WHERE operation = 'booking.create' AND aggregate_key = '<order id>' AND status IN ('FAILED', 'REPLIED')
  AND EXISTS (SELECT 1 FROM booking_order WHERE order_id = aggregate_key::uuid AND status = 'UNKNOWN');
```

**When a cancellation stays "requested",** the log says why: PP never answered, or its answer was no use. Ask PP first here too,
then send the customer's open request once more:

```sql
UPDATE kafka_request SET status = 'PENDING', next_retry_at = now(), attempt_count = 63
WHERE operation = 'booking.cancel' AND status = 'FAILED'
  AND request_id = (SELECT request_id FROM booking_command
                    WHERE order_id = '<order id>' AND kind = 'CANCEL' AND status = 'UNKNOWN');
```

How it works: [117-pr3-booking-command-plan.md](../docs/plans/backend/117-pr3-booking-command-plan.md) §3 and
[120-booking-outcomes-plan.md](../docs/plans/backend/120-booking-outcomes-plan.md).

## Build and test

```bash
./mvnw verify
```

This is the same command CI runs on every PR. Docker must be running, because the full-app test starts a
throwaway PostgreSQL (Testcontainers).

## Layout

```
com.roomscanner.cp
├─ account/          registration, login, Google sign-in, profile    ← has the worked example
├─ search/           search and room lists (asks the Provider Portal)
├─ bookingpayment/   orders, payments, booking commands, cancellations
├─ premium/          the yearly membership, entitlement, expiry
├─ eventnotification/  Events & notifications: events, favourites, reminders (Event…) + inbox, push, emails (Notification…)
├─ review/           reviews, the review shards, rating statistics
└─ shared/
   ├─ error/         the one error format (ErrorResponse, ApiException, ApiExceptionHandler)
   └─ config/        connection settings for Redis and the object store
```

Module names follow the M1 BE container diagram; don't add or rename one without changing card #26 first.
Every module has the same five packages:

| Package | Holds | Rule |
|---|---|---|
| `api` | the module's public interface(s) + their DTOs | **The only package other modules may import** (e.g. `premium.api.PremiumApi`). The service implements it. |
| `controller` | `@RestController` classes | Map HTTP to **one** internal API call and return a DTO. No rules, no repositories, never name a service class. |
| `service` | the internal API interface(s) + `@Service` classes | The internal API is what this module's controllers call. The services implement it (and the `api` interface) with the rules and `@Transactional`. Other modules never import these. |
| `repository` | Spring Data repositories + JPA entities | Only this module's tables. Entities never leave the module. |
| `dto` | Java `record`s | What goes in and out of the API, field names exactly as in the API contract. |

## Adding an endpoint: copy the worked example

`GET /countries` (CP-REG-S04) goes through every layer. Copy its shape:

| Layer | File |
|---|---|
| controller | [account/controller/CountryController.java](src/main/java/com/roomscanner/cp/account/controller/CountryController.java) |
| internal API | [account/service/CountryInternalApi.java](src/main/java/com/roomscanner/cp/account/service/CountryInternalApi.java) |
| service | [account/service/CountryService.java](src/main/java/com/roomscanner/cp/account/service/CountryService.java) |
| repository + entity | [account/repository/CountryRepository.java](src/main/java/com/roomscanner/cp/account/repository/CountryRepository.java), [Country.java](src/main/java/com/roomscanner/cp/account/repository/Country.java) |
| dto | [account/dto/CountryListResponse.java](src/main/java/com/roomscanner/cp/account/dto/CountryListResponse.java), [CountryResponse.java](src/main/java/com/roomscanner/cp/account/dto/CountryResponse.java) |
| table | [db/migration/core/V202612140100__account_country.sql](src/main/resources/db/migration/core/V202612140100__account_country.sql) |
| web test (no DB) | [CountryControllerTest.java](src/test/java/com/roomscanner/cp/account/controller/CountryControllerTest.java) |
| full-app test (real DB) | [CpBackendApplicationTests.java](src/test/java/com/roomscanner/cp/CpBackendApplicationTests.java) |

- **Paths:** write them exactly as in the API contract (`/countries`, `/auth/login`). The frontend calls
  `/api/...` and its dev proxy removes `/api`.
- **Request bodies:** a `record` with Jakarta validation (`@NotBlank`, `@Email`, ...) and `@Valid` on the
  controller parameter. Invalid input becomes `400 VALIDATION_FAILED` with `details` automatically.

## Errors

Every 4xx/5xx sent to a JSON client has the contract's error body (a request asking only for another type, e.g.
`Accept: text/plain`, gets Spring's `406` with no body):

```json
{ "code": "DUPLICATE_EMAIL", "message": "This email is already registered.", "details": [] }
```

- **For a business rule**, throw from the service:
  `throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_EMAIL", "This email is already registered.");`
  Use the code the API contract gives for that endpoint.
- **Don't** write your own `@ExceptionHandler` or return error maps from controllers; the shared
  [ApiExceptionHandler](src/main/java/com/roomscanner/cp/shared/error/ApiExceptionHandler.java) does it.
- Codes the handler uses on its own: `VALIDATION_FAILED` (400), `MALFORMED_REQUEST` (400), `NOT_FOUND` (404),
  `METHOD_NOT_ALLOWED` (405, with the `Allow` header), `INTERNAL_ERROR` (500; the cause goes to the log, never to
  the response).
- Codes for a failing partner, in `CommonErrorCodes`: `PARTNER_TIMEOUT` (504) and `PARTNER_UNAVAILABLE` (502). Search
  uses them; quotes can too.
- **When the client must wait** (423 `ACCOUNT_LOCKED`, throttling): `throw new ApiException(...).retryAfter(duration);`
  adds `Retry-After` in seconds.

## Database changes: Flyway

- Tables are created **only** by migration files in
  [src/main/resources/db/migration/core/](src/main/resources/db/migration/core/). Hibernate only checks
  that the entities match (`ddl-auto: validate`) and refuses to start if they don't.
- **File name:** `V<yyyyMMddHHmm>__<module>_<what>.sql`, e.g. `V202612151430__account_customer.sql`.
  The timestamp keeps versions unique when several people add migrations on different branches.
- **Never edit a migration after it's merged to `dev`**: Flyway checks each file's checksum and stops if an
  applied one changed. Add a new migration instead.
- Column names and types follow the data dictionary (`docs/diagram/m2_diagram/ERD docs/CP-data-dictionary.md`).
  For `char(n)` columns add `@JdbcTypeCode(SqlTypes.CHAR)` on the entity field (see `Country`).
- Seed/test rows are not migrations; they go into the [seed files](#start-with-test-data), which only `dev` and
  `test-data` load.
- The review shards have their own databases and are opened by the review module (BE-M07), not here.

## Redis and the object store

- Two Redis servers with different jobs. Inject the one you need **by name**:
  ```java
  public LoginService(@Qualifier(RedisConfig.AUTH) StringRedisTemplate authRedis) { ... }
  ```
  `RedisConfig.AUTH`: revoked tokens, lockout counters, Google sign-in tickets (saved to disk).
  `RedisConfig.CACHE`: rating statistics (disposable).
- Avatars: inject `S3Client` (already path-style and pointed at RustFS) and `ObjectStoreSettings` for the
  bucket name.
