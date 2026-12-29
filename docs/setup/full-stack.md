# The full setup: everything on, with test data

Card #161. For the joint test with Team 11 and the demo. One command starts the whole Customer Portal in Docker with reviews and Kafka
on (live notices too, once they are merged), and with test accounts and bookings in the database.

For the Team 11 session, follow the [joint test checklist and seed checks](139-joint-test.md) before starting the stack.

For daily work you don't need this: use the normal stack from the [Docker guide](docker-guide.md).

| | Normal stack | Full setup |
|---|---|---|
| Test data | no | yes |
| Signed in automatically | no | no |
| Payments | real Stripe test page (with a key) | the same |
| Reviews | no | yes |
| Kafka | off | on: our own (with the fake Provider Portal), or Team 11's |

## 1. Fill in `infra/.env` once

If you don't have the file yet, copy `.env.example`. Real values never go into Git.

| Setting | What it is | Needed for |
|---|---|---|
| `CP_REVIEW_CURSOR_KEY` | your own random key (see below); keep it the same between restarts | **always**, the command stops without it |
| `STRIPE_SECRET_KEY` | the Stripe test key (`sk_test_…`, ask Tài) | paying |
| `STRIPE_WEBHOOK_SECRET` | the `whsec_…` that `stripe listen` prints | paying: without it an order never becomes "paid" |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | the login of our Mailtrap test inbox (Tài sent it) | registering, and every email |
| `CP_NOTIFICATIONS_ACTIVATION_ENABLED` | `true` | sending the activation email again; without it that call answers `503` |
| `CP_PARTNER_CLIENT` | `kafka` | asking the Provider Portal (Team 11's or the fake one). **Without this line the backend keeps asking its own stub**, also on Team 11's Kafka |
| `KAFKA_…` | Team 11's address, login and group, see [part 3](#3-start-it-with-team-11s-kafka) | Team 11's Kafka only |

Make the random key in PowerShell and paste the result after `CP_REVIEW_CURSOR_KEY=`:
```powershell
$b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```

**Not everything is on `dev` yet.** These parts start by themselves, or with one more setting, once their PR is merged:

| Part | Card | What to add then |
|---|---|---|
| The hotel's answer, cancelling and money back | #120 (PR #152) | nothing; until then a paid booking keeps waiting for approval |
| Writing a review | #127 (PR #154) | nothing; until then CP can't check the stay and answers `502` |
| An order when Team 11's quote has no names | #117 (PR #176) | nothing; until then such an order fails |
| Live notices | #129, #130 | nothing, they are already in the list of `compose.full.yml`; until then a notice shows after a reload |
| Google sign-in | #128 | its two keys, and `-f compose.google.yml` after `-f compose.full.yml` |

## 2. Start it with our own Kafka

With the fake Provider Portal, which answers like Team 11 (set `CP_PARTNER_CLIENT=kafka` first):
```bash
cd infra
docker compose --profile fake-pp -f docker-compose.yml -f compose.full.yml up -d --build --wait
```
What it answers and how to make it refuse or fail: [Docker guide](docker-guide.md#the-fake-provider-portal-118). To start only Kafka and keep
our stub, use `--profile kafka` and leave `CP_PARTNER_CLIENT` out.

Then open http://localhost:5173 and sign in. Every account has the password `Str0ng!pass`:

| Account | Use it for |
|---|---|
| `liv.parker@example.com` | a booking in every state |
| `premium@example.com` | a Premium customer, with saved events |
| `reviewer@example.com` | many past stays |
| `admin@example.com` | managing events: the admin page opens after signing in |

To pay, leave `stripe listen` running, as described in the [backend README](../../backend/README.md#try-a-payment).

**Don't add `compose.reviews.yml`** to this command, nor `compose.live-notifications.yml` (it comes with #129). Each of them sets the list of active
features, and Docker Compose keeps only the last one. `compose.full.yml` has the whole list.

**Stop it:** the same command with `down` instead of `up -d --build --wait`. The data stays.

## 3. Start it with Team 11's Kafka

**First, Tailscale.** Team 11's broker is reached over their Tailscale network (28 Dec), not over the internet. Install Tailscale on this
machine, join their network, and use the broker's Tailscale address below. What to check: §10 of the Kafka document (PR #66).

1. Put these in `infra/.env`. Team 11 sends the address and the login privately:
   ```
   CP_PARTNER_CLIENT=kafka
   KAFKA_BOOTSTRAP_SERVERS=<their Tailscale address>:9092
   KAFKA_CONSUMER_GROUP=sea-cp
   KAFKA_SECURITY_PROTOCOL=SASL_PLAINTEXT
   KAFKA_USERNAME=...
   KAFKA_PASSWORD=...
   ```
2. Use the same command **without** a `--profile`:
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

## 5. Check that it works

1. `docker compose … ps -a`: every service is healthy, and the `-init` services show `Exited (0)`.
2. Sign in as `liv.parker@example.com`: My Bookings shows at least 11 bookings (more after you order), and at least one of them
   can be reviewed. My Reviews shows 2 reviews, about 15 seconds after the first start.
3. Sign in as `premium@example.com`: the account is Premium, and there are 4 events.
4. Search a room and order it. With the Stripe keys: pay with `4242 4242 4242 4242`.

## If something goes wrong

| What you see | Why, and what to do |
|---|---|
| `Provide an independent base64 32-byte key` | `CP_REVIEW_CURSOR_KEY` is empty: part 1 |
| `port is already allocated` | another stack is running, often your normal one: stop it first |
| The backend stops with `KAFKA_…` in its log | that setting is missing or doesn't fit this Kafka: part 3 |
| Healthy, but no answer from Team 11 | look for `disconnected` in the backend's log, and check that Tailscale is connected: part 3 |
| Search works, but Team 11 sees no message from us | `CP_PARTNER_CLIENT=kafka` is missing, so our stub answers: part 1 |
| Registering answers `503 AUTH_DEPENDENCY_UNAVAILABLE` | no Mailtrap login. The account is saved, but its email wasn't sent: part 1 |
| Payments answer `502 PAYMENT_GATEWAY_UNAVAILABLE` | no Stripe key |
| No accounts, or the wrong dates | the database was filled without the test data, or on another day: use an empty one (part 4) |
