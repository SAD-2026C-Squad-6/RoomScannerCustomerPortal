# The full setup: everything on, with test data

Card #161. For the joint test with Team 11 and the demo. One command starts the whole Customer Portal in Docker with reviews, Kafka
and live notices on, and with test accounts and bookings in the database.

For daily work you don't need this: use the normal stack from the [Docker guide](docker-guide.md).

| | Normal stack | Full setup |
|---|---|---|
| Test data | no | yes |
| Signed in automatically | no | no |
| Payments | real Stripe test page (with a key) | the same |
| Reviews | no | yes |
| Kafka | off | on: our own, or Team 11's |

## 1. Fill in `infra/.env` once

If you don't have the file yet, copy `.env.example`. Real values never go into Git.

| Setting | What it is | Needed for |
|---|---|---|
| `CP_REVIEW_CURSOR_KEY` | your own random key (see below); keep it the same between restarts | **always**, the command stops without it |
| `STRIPE_SECRET_KEY` | the Stripe test key (`sk_test_…`, ask Tài) | paying |
| `STRIPE_WEBHOOK_SECRET` | the `whsec_…` that `stripe listen` prints | paying: without it an order never becomes "paid" |
| `KAFKA_…` | Team 11's address, login and group, see [part 3](#3-start-it-with-team-11s-kafka) | Team 11's Kafka only |

Make the random key in PowerShell and paste the result after `CP_REVIEW_CURSOR_KEY=`:
```powershell
$b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```

**Not everything is on `dev` yet.** These parts start by themselves, or with one more setting, once their PR is merged:

| Part | Card | What to add then |
|---|---|---|
| Notices and emails | #88 | `MAIL_USERNAME` and `MAIL_PASSWORD` in `infra/.env` (Tài sends the login) |
| Live notices | #129 | nothing, it is already switched on in `compose.full.yml` |
| Asking the Provider Portal instead of our stub | #117 | `CP_PARTNER_CLIENT=kafka` in `infra/.env` |
| Writing a review | #127 | nothing; until then CP can't check the stay and answers `502` |
| Google sign-in | #128 | its two keys, and `-f compose.google.yml` after `-f compose.full.yml` |

## 2. Start it with our own Kafka

```bash
cd infra
docker compose --profile kafka -f docker-compose.yml -f compose.full.yml up -d --build --wait
```

Then open http://localhost:5173 and sign in. Every account has the password `Str0ng!pass`:

| Account | Use it for |
|---|---|
| `liv.parker@example.com` | a booking in every state |
| `premium@example.com` | a Premium customer, with saved events |
| `reviewer@example.com` | many past stays |
| `admin@example.com` | managing events (its page is still to come) |

To pay, leave `stripe listen` running, as described in the [backend README](../../backend/README.md#try-a-payment).

**Don't add `compose.reviews.yml` or `compose.live-notifications.yml`** to this command. Each of them sets the list of active
features, and Docker Compose keeps only the last one. `compose.full.yml` has the whole list.

**Stop it:** the same command with `down` instead of `up -d --build --wait`. The data stays.

## 3. Start it with Team 11's Kafka

1. Put these in `infra/.env`. Team 11 sends the address and the login privately:
   ```
   KAFKA_BOOTSTRAP_SERVERS=<their address>:9092
   KAFKA_CONSUMER_GROUP=sea-cp
   KAFKA_SECURITY_PROTOCOL=SASL_PLAINTEXT
   KAFKA_USERNAME=...
   KAFKA_PASSWORD=...
   ```
2. Use the same command **without** `--profile kafka`:
   ```bash
   docker compose -f docker-compose.yml -f compose.full.yml up -d --build --wait
   ```

A missing or wrong kind of setting stops the backend at once, and its log names it. But if the address or the password is wrong, the
backend still starts and shows "healthy": it keeps trying to connect. So always look at the log too:
```bash
docker compose -f docker-compose.yml -f compose.full.yml logs backend
```
`disconnected` or `Authentication failed` means there is no connection yet. The `dev` profile is refused on
their Kafka on purpose. When they switch to `SASL_SSL`, see [infra/certs](../../infra/certs/README.md).

## 4. The day you load the test data

The test bookings count their dates from **the day the database is filled for the first time**. Team 11 loads
[our list](../team11-test-bookings.md), whose dates count from **Tue 29 Dec 2026**. So for the joint test:

- Fill an **empty** database between **Tue 29 Dec, 07:00** and **Wed 30 Dec, 07:00** (Vietnam time). On another day our dates and Team
  11's don't match.
- After that, only stop and start it. The dates stay as they are, also on 30 and 31 Dec.
- To keep your own local data, give this database its own project name: add `-p rscp-joint` after `docker compose` in **every** command
  (also in `down` and `logs`). Stop your normal stack first, because both use the same ports.

If the database already had test data, starting again doesn't change its dates.

**Did you fill it before the test reviews (#138) were on `dev`?** Then start once with empty databases. Otherwise the reviews count
their dates from a later day than the bookings, and the two don't match.

## 5. Check that it works

1. `docker compose … ps -a`: every service is healthy, and the `-init` services show `Exited (0)`.
2. Sign in as `liv.parker@example.com`: My Bookings shows 11 bookings, and one of them can be reviewed. My Reviews shows 2
   reviews, about 15 seconds after the first start.
3. Sign in as `premium@example.com`: the account is Premium, and there are 4 events.
4. Search a room and order it. With the Stripe keys: pay with `4242 4242 4242 4242`.

## If something goes wrong

| What you see | Why, and what to do |
|---|---|
| `Provide an independent base64 32-byte key` | `CP_REVIEW_CURSOR_KEY` is empty: part 1 |
| `port is already allocated` | another stack is running, often your normal one: stop it first |
| The backend stops with `KAFKA_…` in its log | that setting is missing or doesn't fit this Kafka: part 3 |
| Healthy, but no answer from Team 11 | look for `disconnected` in the backend's log: part 3 |
| Payments answer `502 PAYMENT_GATEWAY_UNAVAILABLE` | no Stripe key |
| No accounts, or the wrong dates | the database was filled without the test data, or on another day: use an empty one (part 4) |
