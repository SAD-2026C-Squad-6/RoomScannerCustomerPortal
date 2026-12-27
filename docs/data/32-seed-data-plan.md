# Seed-data plan (#32)

**Card:** #32 · **Owner:** Ngọc Tài · **Author:** Nhật Anh · **Reviewer:** Ngọc Tài
**Status:** built in #30: start the backend in the `dev` or `test-data` profile (`backend/README.md`, "Start with test data"). The
reviews (§7) were added in #138 and also need the `reviews` profile. What is still open is in §11
**Sources:** data dictionary (`docs/diagram/m2_diagram/ERD docs/CP-data-dictionary.md`), API contracts, team notes, notifications
interface (PR #62), Premium and events interface (PR #57), Docker stack (PR #60), security plan (PR #49), payment port
(PR #65), fake Provider Portal plan (PR #68).
Prepared with AI assistance.

After `docker compose up` the databases are empty. This document lists the rows to load, so that anyone can log in and
test every page without creating data by hand. Card #30 turns it into scripts.

**(open: Qn)** means: the value can be used now, but question n in §11 is still open and may change it.

---

## 1. Which account to use

Password of every local account: `Str0ng!pass`

| To test | Log in as | What you should see |
|---|---|---|
| My Bookings, booking notices | `liv.parker@example.com` | a booking in every state (§5) |
| My Reviews | `liv.parker@example.com` | 2 reviews, one from each shard |
| Writing a review | `liv.parker@example.com` | booking B8 under "Not Reviewed" |
| Events, favourites, event notice | `premium@example.com` | 4 events, 2 favourites, 1 notice with 2 suggestions |
| Upgrade message, buying Premium again | `expired@example.com` | Premium ended 35 days ago |
| Account not activated | `pending@example.com` | login refused; the activation link is in §3.4 |
| Account locked | `locked@example.com` | follow the steps in §3.5 |
| Admin, managing events | `admin@example.com` | 5 events, one of them cancelled |
| Google sign-in | `google@example.com` | can't be tested with seed data: the Google ID is a placeholder (open: Q4) |
| Rating statistics, comment paging | any account | provider P1: 24 reviews, 22 comments, so 2 pages |
| "No ratings yet" | any account | providers P5 and P6 |

**Reviews need the `reviews` profile** (`docs/setup/reviews.md`). Without it there are no reviews and no rating statistics.

Search results, rooms and prices come from Team 11. On a laptop the fake Provider Portal (card #39) plays their part, with
the same IDs as this document.

---

## 2. Rules for every row

| Rule | Why |
|---|---|
| Every row has a fixed ID. Load with `INSERT … ON CONFLICT DO NOTHING` | Loading twice changes nothing |
| Dates are relative: **T** = the moment of loading, **D** = its date in UTC. `D+14` = 14 days later | "Premium today" stays true whenever the data is loaded |
| Codes, not display text (`SINGLE_TWIN`) | Team notes, 12 Dec |
| Money in the smallest unit: $78 = `7800`, $82.50 = `8250` | Data dictionary §5 |
| No row waits to be sent | Background jobs would send seeded emails or Kafka messages when the app starts |
| Columns not mentioned here: the default, or null if allowed | Shorter tables |

**Dates get old.** A database loaded three weeks ago has three-week-old data. Run `docker compose down -v` and start
again before a demo.

**IDs.** Labels such as B7 are used below. The real ID is the prefix of the table, then the number in 12 digits:
B7 = `40000000-0000-4000-8000-000000000007`.

| Label | Table | Prefix |
|---|---|---|
| A | `account`, `customer` (same ID) | `10000000-0000-4000-8000-` |
| G | `sso_identity` | `11000000-0000-4000-8000-` |
| K | `activation_token` | `12000000-0000-4000-8000-` |
| S | `premium_subscription` | `20000000-0000-4000-8000-` |
| E | `regional_event` | `30000000-0000-4000-8000-` |
| F | `event_favorite` | `31000000-0000-4000-8000-` |
| B | `booking_order` | `40000000-0000-4000-8000-` |
| PB | `payment_attempt` of a booking (PB7 pays B7) | `41000000-0000-4000-8000-` |
| PS | `payment_attempt` of Premium (PS1 pays S1) | `42000000-0000-4000-8000-` |
| C | `booking_command` (C7 belongs to B7) | `43000000-0000-4000-8000-` |
| M | `return_payout` | `44000000-0000-4000-8000-` |
| R | `review`, `review_locator`, `review_archive` | `50000000-0000-4000-8000-` |
| N | `notification` | `60000000-0000-4000-8000-` |

Two more columns need a unique UUID:

- `premium_subscription.purchase_key` = the row's own ID.
- `payment_attempt.idempotency_key` = the row's own ID for a booking. For Premium it is calculated from the purchase key
  (payment port §4.2): `UUID.nameUUIDFromBytes(("PREMIUM:" + purchaseKey).getBytes(UTF_8))`. PS1 =
  `6672143b-6aa7-3b92-b44b-bd82c54f4b4b`, PS2 = `0cdb66d6-790d-3d71-9071-745a74cb841b`.

**Loading order** (a row needs its parent first):

1. Core: `country`, `currency`, `city`
2. Core: `account`, `customer`, `sso_identity`, `activation_token`
3. Core: `premium_subscription`, `regional_event`, `event_favorite`
4. Core: `booking_order`, `payment_attempt`, `booking_command`, `booking_mirror`, `return_payout`
5. Core: `notification`, `notification_suggestion`
6. Each shard: `provider_review_state`, `review`, `review_score`, `review_feedback`, `review_archive`, `review_outbox`
7. Core: `review_locator`, filled by the app from `review_outbox` (§7.4)

**How the rows are loaded** (built in #30 and #138, files in `backend/src/main/resources/db/seed/`).

- **Flyway loads them**, the tool that also creates the tables. The seed files are in their own folder, not between the
  migrations, and the folder is switched on only in the `dev` and `test-data` profiles.
- **Repeatable files** (`R__…sql`): Flyway runs them after all normal migrations, so the tables already exist, and again
  only when a file changes. `ON CONFLICT DO NOTHING` makes the second run safe. The review file also leaves out reviews that
  were changed or deleted since then.
- **Two folders:** `core` for the core database, and `review-shard` for both shards. The review module opens the shards and
  loads their file when `cp.review.seed` is on (in `dev` and `test-data`). The same file runs on each shard and keeps only
  the providers of that shard.
- **One loading day for all databases:** the day core loaded its test bookings. The review module looks it up in Flyway's
  own table in core, so the reviews fit their bookings, also when the shards are filled days later.
- **Our own lists (§4.1) are normal migrations, not seed files.** The app always needs them, also without the test
  accounts: countries, currencies and cities are in `db/migration/core/V202612181500__reference_data.sql`, which runs
  in every profile, Docker included. The rating categories and options are in
  `db/migration/review-shard/V202612220902__review_catalogue.sql`.
- **After a change to a seed file, start with an empty database.** Rows that already exist are not updated.

---

## 3. Accounts

### 3.1 `account`

| ID | `email_normalized` | `calling_code` + `national_number` | `auth_method` | `role` | `status` |
|---|---|---|---|---|---|
| A1 | `liv.parker@example.com` | +84 912345678 | LOCAL | CUSTOMER | ACTIVE |
| A2 | `premium@example.com` | +84 912345602 | LOCAL | CUSTOMER | ACTIVE |
| A3 | `expired@example.com` | +61 412345603 | LOCAL | CUSTOMER | ACTIVE |
| A4 | `google@example.com` | +84 912345604 | SSO | CUSTOMER | ACTIVE |
| A5 | `pending@example.com` | +84 912345605 | LOCAL | CUSTOMER | PENDING_ACTIVATION |
| A6 | `locked@example.com` | +61 412345606 | LOCAL | CUSTOMER | ACTIVE |
| A7 | `reviewer@example.com` | +84 912345607 | LOCAL | CUSTOMER | ACTIVE |
| A8 | `admin@example.com` | +84 912345608 | LOCAL | ADMIN | ACTIVE |

- `password_hash`: an Argon2id hash of the password in §1 for the local accounts, null for A4 (an SSO account has no
  password). It starts with `$argon2id$`, without Spring's `{argon2}` in front (Kiếm Minh, PR #69). #30 creates one hash per
  account, with the same encoder as the login code.
- `phone_e164` is generated by the database.
- `created_at` and `activated_at` = T−500 days. A5: `created_at` = T, `activated_at` = null.
- A1, A5 and A8 have the same emails, password and roles as the frontend login mocks (PR #56).

### 3.2 `customer` (all except A8: an admin has no customer profile)

| ID | `residence_country_code` | `birthday` |
|---|---|---|
| A1 | AU | 1998-04-12 |
| A2 | VN | 1995-09-30 |
| A3 | AU | 1990-01-15 |
| A4 | VN | 2001-06-08 |
| A5 | VN | 2000-02-29 |
| A6 | AU | 1988-11-03 |
| A7 | VN | 1993-07-21 |

`passport_ciphertext` and `avatar_object_key` are null. The passport is encrypted with a key that SQL doesn't have, and
the picture is a file in RustFS. Both can be added on the Profile page.

### 3.3 `sso_identity`

| ID | `account_id` | `provider` | `provider_subject` | `email_at_link` |
|---|---|---|---|---|
| G1 | A4 | GOOGLE | `seed-google-subject-a4` (open: Q4) | `google@example.com` |

### 3.4 `activation_token`

| ID | `account_id` | `token_hash` | `created_at` | `expires_at` | `consumed_at` |
|---|---|---|---|---|---|
| K1 | A5 | SHA-256 of `seed-activation-token-a5-for-local-tests-00` | T | T + 24 hours | null |

Use the token `seed-activation-token-a5-for-local-tests-00` in the activation link (43 characters: #82 refuses any
other length). It works once, within 24 hours after loading.

### 3.5 A locked account: steps, not a row

The lock is in the Auth Redis (`login-fail:{account_id}`, `login-lock:{account_id}`), so there is nothing to load.

1. Log in as `locked@example.com` with a wrong password, 5 times within 60 seconds.
2. The next login, even with the right password, answers `423` with `Retry-After`. The page shows a countdown.
3. After 15 minutes the account works again. Nobody else needs A6, so the test blocks no other account.

---

## 4. Reference data and shared IDs

### 4.1 Our own lists

| Table | Rows |
|---|---|
| `country` | The full ISO 3166-1 list (two-letter code, English name): a customer may live in any country |
| `currency` | `USD` (exponent 2, US dollar), `VND` (0, Vietnamese dong), `AUD` (2, Australian dollar) |
| `rating_category` (both shards) | `SERVICE` Service, `FRIENDLINESS` Friendliness, `ROOM` Room |
| `feedback_option` (both shards) | The 18 codes and labels of the External contract §6. `SERVICE_HIGH_1` = category SERVICE, group HIGH, slot 1 |
| `review_bucket_map` | 128 rows: buckets 0–63 → shard 0, 64–127 → shard 1, `map_version` 1 |

`city` is our copy of Team 11's list. These are the four city IDs named in the squad agreement:

| `city_id` | `country_code` | `name` | `time_zone` |
|---|---|---|---|
| `VN-HCM` | VN | Ho Chi Minh City | Asia/Ho_Chi_Minh |
| `VN-VTR` | VN | Viet Tri City | Asia/Ho_Chi_Minh |
| `AU-SYD` | AU | Sydney | Australia/Sydney |
| `AU-MEL` | AU | Melbourne | Australia/Melbourne |

`review_shard`: the numbers in Docker start at 1, ours start at 0.

| `shard_no` | Docker service | `host`, `port` on a laptop | `host`, `port` inside Docker | `database_name` | `status` |
|---|---|---|---|---|---|
| 0 | `review-shard-1` | `localhost`, 5433 | `review-shard-1`, 5432 | `cp_review` | ACTIVE |
| 1 | `review-shard-2` | `localhost`, 5434 | `review-shard-2`, 5432 | `cp_review` | ACTIVE |

These rows and `review_bucket_map` are not in a seed file. In Docker the app adds them at the first start
(`LocalReviewDirectory`, #125). For a backend that runs outside Docker, see `docs/setup/reviews.md`.

### 4.2 Providers and rooms (shared with Team 11)

These rows are Team 11's data; ours only stores the IDs. The fake Provider Portal uses the same ones. **This is the only
table to change if Team 11 uses other IDs.** The rest of the document uses P1 to P6.

| Label | Provider | `type` | `cityId` | Room | `pricePerNight` |
|---|---|---|---|---|---|
| P1 | Saigon River Boutique | HOTEL | `VN-HCM` | Single/Twin Bed, `SINGLE_TWIN` | 7000 USD |
| P2 | Ben Thanh Guesthouse | HOMESTAY | `VN-HCM` | Bunk Bed, `BUNK` | 3700 USD |
| P3 | Harborview Hostel | MOTEL_HOSTEL | `AU-SYD` | Single/Twin Bed, `SINGLE_TWIN` | 7800 USD |
| P4 | Bondi Coast Suites | RESORT | `AU-SYD` | Double Bed, `DOUBLE` | 16000 USD |
| P5 | Yarra Laneway Inn | HOTEL | `AU-MEL` | Double Bed, `DOUBLE` | 12300 USD |
| P6 | Hung Temple Hotel | HOTEL | `VN-VTR` | Single/Twin Bed, `SINGLE_TWIN` | 2900 USD |

Their IDs, and the review shard that follows from the `providerId`:

| Label | `providerId` | Bucket | Shard | `roomId` |
|---|---|---|---|---|
| P1 | `a0000000-0000-4000-8000-000000000001` | 124 | 1 | `b0000000-0000-4000-8000-000000000001` |
| P2 | `a0000000-0000-4000-8000-000000000002` | 10 | 0 | `b0000000-0000-4000-8000-000000000002` |
| P3 | `a0000000-0000-4000-8000-000000000003` | 85 | 1 | `b0000000-0000-4000-8000-000000000003` |
| P4 | `a0000000-0000-4000-8000-000000000004` | 15 | 0 | `b0000000-0000-4000-8000-000000000004` |
| P5 | `a0000000-0000-4000-8000-000000000005` | 104 | 1 | `b0000000-0000-4000-8000-000000000005` |
| P6 | `a0000000-0000-4000-8000-000000000012` | 27 | 0 | `b0000000-0000-4000-8000-000000000012` |

Bucket = `sha256(providerId) mod 128`, calculated on the ID as text. **If an ID changes, its shard can change:**
calculate it again. P1, P2, P3 and P4 have reviews, so both shards must still be used by them.

---

## 5. Bookings and payments

How the tables work together:

- `booking_order` is our own checkout record. Its status says how far our request to Team 11 got.
- `booking_mirror` is our copy of Team 11's booking. It exists only after they accepted the order.
- `return_payout` is the money that goes back to the customer.

### 5.1 `booking_order`

| ID | Customer | Provider | `check_in` → `check_out` | Rooms / adults / children | Total | `status` | `created_at` |
|---|---|---|---|---|---|---|---|
| B1 | A1 | P3 | D+30 → D+32 | 1 / 2 / 0 | 15600 USD | DRAFT | T−2 days |
| B2 | A1 | P5 | D+40 → D+42 | 1 / 2 / 0 | 24600 USD | PAID | T−1 day |
| B3 | A1 | P4 | D+21 → D+23 | 1 / 2 / 1 | 32000 USD | SENT | T−1 day |
| B4 | A1 | P1 | D+25 → D+27 | 1 / 2 / 0 | 14000 USD | UNKNOWN | T−1 day |
| B5 | A1 | P6 | D+10 → D+11 | 1 / 1 / 0 | 2900 USD | REJECTED | T−3 days |
| B6 | A1 | P3 | D+14 → D+17 | 1 / 2 / 0 | 23400 USD | ACCEPTED | T−1 day |
| B7 | A1 | P5 | D+45 → D+48 | 2 / 3 / 1 | 73800 USD | ACCEPTED | T−4 days |
| B8 | A1 | P1 | D−9 → D−7 | 1 / 2 / 0 | 14000 USD | ACCEPTED | T−20 days |
| B9 | A1 | P2 | D−60 → D−58 | 1 / 1 / 0 | 7400 USD | ACCEPTED | T−75 days |
| B10 | A1 | P1 | D−90 → D−87 | 1 / 2 / 0 | 21000 USD | ACCEPTED | T−100 days |
| B11 | A1 | P6 | D−45 → D−43 | 1 / 2 / 0 | 5800 USD | ACCEPTED | T−60 days |
| B12 | A1 | P4 | D+5 → D+7 | 1 / 2 / 0 | 32000 USD | ACCEPTED | T−10 days |
| B13 | A2 | P4 | D+35 → D+37 | 1 / 2 / 0 | 28800 USD | ACCEPTED | T−5 days |
| B14–B46 | A7 | see 5.5 | past | 1 / 1 / 0 | one night | ACCEPTED | see 5.5 |

- Total = nights × rooms × price in §4.2. `discount_minor` = 0 and `membership_at_quote` = STANDARD, except for B13.
- **B13 is the Premium booking:** PREMIUM, `subtotal_minor` 32000, `discount_minor` 3200 (10%), `total_minor` 28800,
  `discount_package_id` = `c0000000-0000-4000-8000-000000000004`, `discount_package_version` = 1.
- `provider_id` and `room_id`: from §4.2. `property_time_zone`: the time zone of the provider's city.
- `quote_id`: `qte_seed_b01` to `qte_seed_b46`, the number of the order (open: Q2). `quote_expires_at` = `created_at` + 15 minutes.
- `room_snapshot`: provider name, room name and room type from §4.2, and an empty image list.

### 5.2 `payment_attempt`

One per order. `gateway` = `STRIPE_SANDBOX`, amount and currency = the order's total.

| Payments | `status` | Other values |
|---|---|---|
| PB1 | FAILED | `failure_reason` = `card_declined: insufficient_funds`, `gateway_payment_ref` null, `succeeded_at` null |
| PB2 to PB46 | SUCCEEDED | `gateway_payment_ref` = `pi_seed_b02` … `pi_seed_b46`, `succeeded_at` = the order's `created_at` + 5 minutes |

`created_at` = the order's `created_at` + 2 minutes, for all of them.

These payments don't exist in Stripe. Paying for B1 again isn't possible, because its quote has expired: make a new
booking to test a real payment.

### 5.3 `booking_command` and `booking_mirror`

| Order | CREATE command | `booking_status` | `partner_version` | Other values | Shown in My Bookings |
|---|---|---|---|---|---|
| B1 | none | no row | | | not paid, so not shown |
| B2 | none | no row | | | Pending & Active, waiting for Team 11 |
| B3 | SENT | no row | | | Pending & Active, waiting for Team 11 |
| B4 | UNKNOWN | no row | | | Pending & Active, waiting for Team 11 |
| B5 | REJECTED | no row | | `failure_code` = INSUFFICIENT_AVAILABILITY | Past, rejected |
| B6 | ACCEPTED | PENDING_APPROVAL | 1 | | Pending & Active |
| B7 | ACCEPTED | CONFIRMED | 2 | | Pending & Active, can be cancelled |
| B8 | ACCEPTED | CONFIRMED | 2 | no review | **Not Reviewed** |
| B9, B10 | ACCEPTED | CONFIRMED | 2 | reviewed (§7) | Past |
| B11 | ACCEPTED | CANCELLED | 3 | by CUSTOMER, at T−50 days | Past, money returned |
| B12 | ACCEPTED | CANCELLED | 3 | by RECEPTIONIST, at T−2 days | Past, payout failed |
| B13 | ACCEPTED | CONFIRMED | 2 | | Pending & Active (A2) |
| B14–B46 | ACCEPTED | CONFIRMED | 2 | reviewed, except B46 | Past (A7) |

- The card names only the order statuses. The confirmed, cancelled and payout cases are added because My Bookings shows
  them.
- `booking_ref`: `bkg_seed_b06` to `bkg_seed_b46`, the number of the order (open: Q2). The references have no date in them,
  because our dates move with the day of loading. `original_payment_ref` = the payment's `gateway_payment_ref`.
- B4: the fake Provider Portal already has `bkg_seed_b04`, but its answer got lost. We don't know the reference, so B4
  has no `booking_mirror` row.
- `confirmed_at` = the order's `created_at` + 1 day for every CONFIRMED booking (B7 to B10, B13 to B46), and for B11 and B12:
  they were confirmed first, then cancelled. B6 is still waiting, so null.
- CREATE commands: `created_at` = the order's `created_at` + 6 minutes, after the payment. `resolved_at` = the order's
  `created_at` + 10 minutes for ACCEPTED and REJECTED, null for SENT and UNKNOWN.
- B11 also has a CANCEL command (ID C111), ACCEPTED: `created_at` = T−50 days − 1 minute, `resolved_at` = T−50 days. B12 has none: the receptionist cancelled it.
- `request_id` is null on every command, because `kafka_request` stays empty (§10).
- `partner_version`: Team 11 counts per order, payouts included. Accepted 1, confirmed 2, cancelled 3, payout pending 4,
  payout succeeded or failed 5. A rejected order starts at 1 with its rejection.

**For whoever builds the booking module:** B2, B3 and B4 stay as they are only if the resend job works from
`kafka_request`. If it also picks up orders or commands by status, it would send them to Team 11 at start-up.

### 5.4 `return_payout`

| ID | `payment_id` | Order's booking | Amount | `status` | `payout_ref` | `partner_version` |
|---|---|---|---|---|---|---|
| M1 | PB5 | `booking_ref` null: rejected, so no booking | 2900 USD | PENDING | null | 2 |
| M2 | PB11 | B11 | 5800 USD | SUCCEEDED | `po_seed_b11` | 5 |
| M3 | PB12 | B12 | 32000 USD | FAILED | null | 5 |

- M3: `failure_reason` = `payout_failed: recipient_account_invalid`, the example of the External contract.
- `updated_at`: M1 = T−3 days + 10 minutes (the rejection), M2 = T−48 days (as N8), M3 = T−2 days (the cancellation).

### 5.5 Extra bookings behind the reviews (B14 to B46)

One booking can have only one active review, and `review_locator` needs a real booking. So 34 active reviews need 34
bookings: A1 has 2 (B9, B10) and A7 has 32 (B14–B45). B46 belongs to the deleted review.

| Orders | Provider | Count |
|---|---|---|
| B14–B36 | P1 | 23 |
| B37–B39 | P2 | 3 |
| B40–B42 | P3 | 3 |
| B43–B45 | P4 | 3 |
| B46 | P1 | 1 |

The loader can create them in a loop. For order number *n* from 14 to 46: `check_in` = D − (3 × *n* − 19), one night,
`created_at` = `check_in` − 10 days. B14 starts on D−23 and B46 on D−119, so the stays never overlap.

---

## 6. Premium, events and favourites

### 6.1 `premium_subscription`

A customer is Premium while a PAID period covers today. There is no flag.

| ID | Customer | `purchase_status` | `starts_at` | `ends_at` | `expiry_notified_at` |
|---|---|---|---|---|---|
| S1 | A2 | PAID | T−30 days | `starts_at` + 1 year | null |
| S2 | A3 | PAID | T−35 days − 1 year | T−35 days | T−35 days |

- Amount 10000 USD, `created_at` = `starts_at` − 10 minutes. Payments PS1 and PS2: SUCCEEDED, 10000 USD, `gateway_payment_ref` =
  `pi_seed_s01` and `pi_seed_s02`, `created_at` = `starts_at` − 5 minutes, `succeeded_at` =
  `starts_at`.
- `payment_ref` = the payment's `gateway_payment_ref`, `failure_reason` = null.
- `payment_ref`, `failure_reason` (PR #65) and `expiry_notified_at` (PR #57) are agreed, but not in the data dictionary
  yet. They must be in the migration before this table is loaded.
- S2 is marked as already notified, so the daily job doesn't send its email again.

### 6.2 `regional_event` (created by A8, `version` 1, E5 `version` 2 because cancelling is an edit; invented events)

| ID | `city_id` | `name` | `location` | `starts_at` | `ends_at` | `status` | Tests |
|---|---|---|---|---|---|---|---|
| E1 | `AU-MEL` | Yarra Riverside Food Week | Southbank Promenade | D−1, 10:00 | D+5, 22:00 | PUBLISHED | Under way: a new favourite is notified at once |
| E2 | `VN-HCM` | Saigon Street Music Nights | Nguyen Hue Walking Street | D+20, 18:00 | D+22, 22:00 | PUBLISHED | Within 2 months: notified at once |
| E3 | `AU-SYD` | Harbour Lights Festival | Circular Quay | D+100, 18:00 | D+107, 23:00 | PUBLISHED | More than 2 months away: notified later |
| E4 | `VN-VTR` | Hung Temple Culture Days | Hung Temple | D+150, 08:00 | D+153, 20:00 | PUBLISHED | More than 2 months away, not a favourite |
| E5 | `VN-HCM` | Mekong Boat Parade | Bach Dang Wharf | D+60, 09:00 | D+60, 17:00 | CANCELLED | Must not appear in the customer's list |

Times are local to the city and stored in UTC. `description`: one or two sentences per event, written by the loader.
`created_at` = T−20 days.

### 6.3 `event_favorite` (A2)

| ID | Event | `created_at` | `notify_at` | `notified_at` | `scheduled_event_version` |
|---|---|---|---|---|---|
| F1 | E2 | T−5 days | T−5 days: the trigger had passed, so at once | T−5 days | 1 |
| F2 | E3 | T−5 days | 00:00 Sydney time, on E3's start date − 2 months − 1 day | null | 1 |

To see a live notice, sign in as A2 and favourite E1. This needs the Kafka connection with Team 11.

---

## 7. Reviews

### 7.1 Active reviews

- Each review has an Overall score and exactly 3 `review_score` rows. Overall is its own score, not an average.
- **Ticks** are the preset options (`review_feedback.slot` 1 or 2) and follow the stars: 1–2 stars LOW, 3 stars MID, 4–5 stars HIGH.
  Example: Service `3 (1, 2)` = `SERVICE_MID_1` and `SERVICE_MID_2`.
- All 18 options are used at least once.

| Review | Booking | Provider | Overall | Service (ticks) | Friendliness (ticks) | Room (ticks) | Comment |
|---|---|---|---|---|---|---|---|
| R1 | B9 | P2 | 5 | 5 (1, 2) | 5 (1) | 4 (1) | Very kind hosts and a great breakfast. |
| R2 | B10 | P1 | 4 | 4 (1) | 5 (2) | 4 (1) | Great stay, I would come back. |
| R3 | B14 | P1 | 5 | 5 (1, 2) | 5 (1) | 4 (1) | Great location next to the river and very helpful staff. |
| R4 | B15 | P1 | 4 | 4 (1) | 5 (1, 2) | 4 (1) | Quiet room, easy check-in. |
| R5 | B16 | P1 | 5 | 5 (2) | 4 (1) | 5 (1, 2) | The room was spotless every day. |
| R6 | B17 | P1 | 3 | 3 (1) | 4 (1) | 3 (2) | Fine for one night, nothing special. |
| R7 | B18 | P1 | 4 | 4 (1, 2) | 4 (–) | 4 (1) | Good breakfast and fast Wi-Fi. |
| R8 | B19 | P1 | 2 | 2 (1) | 3 (1) | 2 (1) | Waited a long time at reception and the bathroom was not clean. |
| R9 | B20 | P1 | 5 | 4 (1) | 5 (1) | 5 (1) | We would stay here again. |
| R10 | B21 | P1 | 4 | 5 (1) | 4 (2) | 3 (1) | Lovely staff, the room is a bit small. |
| R11 | B22 | P1 | 5 | 5 (1, 2) | 5 (1, 2) | 5 (1, 2) | Everything was perfect. |
| R12 | B23 | P1 | 1 | 1 (1, 2) | 2 (2) | 1 (1, 2) | The air conditioning did not work and nobody came to fix it. |
| R13 | B24 | P1 | 4 | 4 (2) | 4 (1) | 4 (2) | Close to the city centre. |
| R14 | B25 | P1 | 3 | 3 (2) | 3 (1, 2) | 4 (1) | Service changed from day to day. |
| R15 | B26 | P1 | 5 | 5 (1) | 5 (2) | 4 (–) | They helped us book a taxi at midnight. |
| R16 | B27 | P1 | 4 | 4 (–) | 5 (1) | 5 (1) | Comfortable bed. |
| R17 | B28 | P1 | 5 | 4 (1) | 4 (1) | 5 (2) | Nice view from the window. |
| R18 | B29 | P1 | 4 | 3 (1) | 4 (1) | 4 (1) | Good value for the price. |
| R19 | B30 | P1 | 2 | 3 (2) | 2 (1) | 3 (1) | The staff did not seem interested. |
| R20 | B31 | P1 | 5 | 5 (2) | 5 (1) | 5 (1, 2) | Clean, quiet and friendly. |
| R21 | B32 | P1 | 4 | 4 (1) | 4 (–) | 4 (1) | Check-out was quick. |
| R22 | B33 | P1 | 3 | 2 (2) | 3 (2) | 3 (2) | The lift was broken for two days. |
| R23 | B34 | P1 | 5 | 5 (1) | 5 (1, 2) | 4 (2) | Best stay of our trip. |
| R24 | B35 | P1 | 4 | 4 (1) | 4 (1) | 4 (–) | *none* |
| R25 | B36 | P1 | 5 | 5 (–) | 5 (–) | 5 (–) | *none* |
| R26 | B37 | P2 | 5 | 5 (1) | 5 (1, 2) | 4 (1) | Felt like staying with family. |
| R27 | B38 | P2 | 3 | 3 (–) | 4 (1) | 3 (1) | Simple but clean. |
| R28 | B39 | P2 | 4 | 4 (2) | 5 (2) | 4 (–) | *none* |
| R29 | B40 | P3 | 4 | 4 (1) | 4 (1) | 3 (2) | Good hostel near the harbour. |
| R30 | B41 | P3 | 2 | 2 (2) | 3 (1) | 2 (2) | Too noisy at night. |
| R31 | B42 | P3 | 5 | 5 (1, 2) | 5 (1) | 4 (1) | Met great people here. |
| R32 | B43 | P4 | 5 | 5 (2) | 4 (1) | 5 (1, 2) | The beach is two minutes away. |
| R33 | B44 | P4 | 4 | 3 (1) | 4 (2) | 5 (1) | Beautiful room, slow breakfast service. |
| R34 | B45 | P4 | 4 | 4 (–) | 4 (–) | 4 (–) | *none* |

- `customer_id` = the booking's customer: A1 for R1 and R2, A7 for the others.
- `created_at` and `updated_at` = the booking's `check_out` + 1 day, `record_version` = 1.
- `eligibility_snapshot`: the 8 fields the review code saves. `bookingRef`, `customerId` and `providerId` of the booking,
  `eligible` true, `eligibleFrom` = check-in, the city's `timeZone`, `reason` null, `checkedAt` = `created_at`.

### 7.2 What the statistics must show

The numbers a tester should see, calculated from 7.1 and rounded to one decimal, as the app does:

| Provider | Shard | Reviews | With a comment | Overall | Service | Friendliness | Room |
|---|---|---|---|---|---|---|---|
| P1 | 1 | 24 | 22 | 4.0 | 3.9 | 4.1 | 3.9 |
| P2 | 0 | 4 | 3 | 4.3 | 4.3 | 4.8 | 3.8 |
| P3 | 1 | 3 | 3 | 3.7 | 3.7 | 4.0 | 3.0 |
| P4 | 0 | 3 | 2 | 4.3 | 4.0 | 4.0 | 4.7 |

Service of P1: `SERVICE_HIGH_1` is ticked in 12 of 24 reviews, so 50%.

`provider_review_state`: one row each for P1 to P4, on their shard, `statistics_version` = number of reviews (P1: 26,
because the deleted review was added and then removed). P5 and P6 have no row: "No ratings yet".

### 7.3 A deleted review: `review_archive`

| ID | Booking | Provider | Customer | `review_snapshot` | `archived_at` |
|---|---|---|---|---|---|
| R35 | B46 | P1 | A7 | Overall 1, Service 1, Friendliness 1, Room 1, no ticks, comment "Posted by mistake." | T−30 days |

`review_snapshot` has the shape the review code saves: `{ review, eligibility }`.

It must not count in the statistics or appear in My Reviews. B46 is therefore "Not Reviewed" again, which is allowed
(team notes, 13 Dec).

### 7.4 `review_locator` (core)

One row per review, R1 to R35: same `review_id`, provider, customer and booking, `shard_no` from §4.2. `record_state` =
ACTIVE and `record_version` = 1. R35 is ARCHIVED with `record_version` = 2.

The seed file doesn't write these rows itself: in Docker, core is loaded before `review_shard` has its two rows. It puts one
message per review in `review_outbox` on the shard, and the app copies them to `review_locator` within about 15 seconds, the
same way as for a real review.

---

## 8. Notifications

`delivery_status` = SENT for all, with `delivered_at` = `created_at`. `published_at` = `created_at` for IN_APP and null
for EMAIL (agreed in PR #51; the column is added to the data dictionary by PR #59).

| ID | Customer | `kind` | About | `channel` | Title | `created_at` | `read_at` |
|---|---|---|---|---|---|---|---|
| N1 | A2 | EVENT | E2, favourite F1 | IN_APP | Saigon Street Music Nights is coming up | T−5 days | null |
| N2 | A2 | SUBSCRIPTION | S1 | IN_APP | Your Premium membership is active | T−30 days | T−29 days |
| N3 | A3 | SUBSCRIPTION | S2 | IN_APP | Your Premium membership has ended | T−35 days | null |
| N4 | A3 | SUBSCRIPTION | S2 | EMAIL | Your Premium membership has ended | T−35 days | null |
| N5 | A1 | BOOKING | B7 | IN_APP | Your booking is confirmed | T−3 days | null |
| N6 | A1 | BOOKING | B7 | EMAIL | Your booking is confirmed | T−3 days | null |
| N7 | A1 | BOOKING | B11 | IN_APP | Your booking was cancelled | T−50 days | T−49 days |
| N8 | A1 | BOOKING | B11 | IN_APP | Your money has been returned | T−48 days | T−47 days |
| N9 | A1 | BOOKING | B5 | IN_APP | Your booking was not accepted | T−3 days + 10 minutes | null |

- The inbox shows only IN_APP rows. Unread: A1 has 2, A2 has 1, A3 has 1. N4 and N6 check that email rows stay hidden.
- N1: `event_version` = 1, `favorite_instance_id` = F1.
- `content_snapshot`: title, body and the details of the notice (PR #62, §3.1), with the payout state at that moment:
  PENDING for N7 and N9, SUCCEEDED for N8. N1 also has the link
  `/search?cityId=VN-HCM`.
- `dedupe_key` starts with the customer and the channel (PR #62, §4). `{A1}` and `{B7}` stand for the full IDs:

| ID | `dedupe_key` |
|---|---|
| N1 | `{A2}:IN_APP:EVENT:{F1}:1` |
| N2 | `{A2}:IN_APP:PREMIUM_ACTIVATED:{S1}` |
| N3 | `{A3}:IN_APP:PREMIUM_EXPIRED:{S2}` |
| N4 | `{A3}:EMAIL:PREMIUM_EXPIRED:{S2}` |
| N5 | `{A1}:IN_APP:BOOKING:{B7}:2` |
| N6 | `{A1}:EMAIL:BOOKING:{B7}:2` |
| N7 | `{A1}:IN_APP:BOOKING:{B11}:3` |
| N8 | `{A1}:IN_APP:BOOKING:{B11}:5` |
| N9 | `{A1}:IN_APP:BOOKING:{B5}:1` |

`notification_suggestion` for N1, in Team 11's order (highest rating first):

| `rank` | Provider | `overall_rating` | `nightly_amount_minor` | Room |
|---|---|---|---|---|
| 1 | P2 | 4.25 | 3700 USD | Bunk Bed, `BUNK` |
| 2 | P1 | 3.96 | 7000 USD | Single/Twin Bed, `SINGLE_TWIN` |

`provider_id`: from §4.2. `logo_url`: null.

---

## 9. Card checklist

| Asked for | Where |
|---|---|
| Normal, Premium, expired Premium, Google-linked, pending, admin | §3 (Google: placeholder ID) |
| Locked out, as steps | §3.5 |
| Countries, currencies, cities | §4.1 |
| Orders in DRAFT, PAID, SENT, ACCEPTED, REJECTED, UNKNOWN, with payments | §5.1 to 5.3 |
| Past ACCEPTED stay without a review | B8 |
| Reviews on both shards, right star groups, over 20 comments | §7 |
| Published and cancelled events, within and beyond 2 months, favourites | §6.2, §6.3 |
| The three kinds of notification, read and unread, with 2 suggestions | §8 |

## 10. Tables left empty on purpose

| Table | Why |
|---|---|
| `refresh_token` | Created by a real login |
| `core_outbox`, `kafka_request` | Rows waiting here would be sent for real when the app starts |
| `inbox_message` | Filled by real messages from Team 11 |

`review_outbox` does get rows (§7.4): they only go to our own `review_locator`, never to Team 11.

With these 4, all 32 tables of the data dictionary are covered.

---

## 11. Questions

| # | Question | Answer | Still open |
|---|---|---|---|
| Q1 | Which provider, room and Premium package IDs? | Our provider IDs, and Team 11's own room IDs, package ID and USD prices (their answer B1, 21 Dec): see §4.2 and §5.1 | Nothing. If a provider ID changes, change §4.2 and calculate its shard again |
| Q2 | Which `bookingRef` and `quoteId`? | `bkg_seed_bNN` and `qte_seed_bNN` (Ngọc Tài, card #32) | **Team 11**, through Ngọc Tài: can they load the same bookings? Without them, cancelling or reviewing a seeded booking fails in the joint test |
| Q3 | bcrypt or Argon2id, and in which format? | Argon2id (PR #49), stored as `$argon2id$…` without `{argon2}` in front (Kiếm Minh, PR #69) | Nothing |
| Q4 | Is there a Google test account? | No answer yet, so a placeholder is used | **Ngọc Tài**: is the placeholder enough? A real person's Google ID or email must not be in Git |
| Q5 | Can we plan with the columns that are not in the data dictionary yet? | Yes, agreed in PR #51, #57 and #65 | Nothing to decide. The columns must exist before the rows are loaded |
