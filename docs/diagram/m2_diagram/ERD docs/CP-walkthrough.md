# Customer Portal: walkthrough with tables

**Owner:** Huỳnh Ngọc Tài · **Last updated:** 2026-12-25 (Milestone 2) · **Companion to:** [`CP-ERD.drawio`](../CP-ERD.drawio), [`Shared-ERD.drawio`](../Shared-ERD.drawio), [`CP-data-dictionary.md`](CP-data-dictionary.md), [`docs/api-contract/`](../../../api-contract/)
**Same story, other views:** [backend walkthrough](../BE%20docs/CP-backend-walkthrough.md) (modules and components) · [frontend walkthrough](../FE%20docs/CP-frontend-walkthrough.md) (screens, hooks and services). The section numbers match: §6 is booking in all three.

This file follows one customer, Liv, through the app from sign-up to review, and names **every table each step reads or writes**. Use it next to the ERD to see why each table exists.

How to read it:
- **Bold** names are CP tables.
- *pp_ names in italics* are PP's own data (the reference boxes on the CP ERD, with the API's camelCase field names; the shared ERD shows Team 11's real tables). CP only stores their IDs, and PP stores a few of ours.
- "→" means "a row is written here".
- **What is built:** the story describes the finished system. The table shows which tables exist so far.

| Tables | State on 27 Dec 2026 |
|---|---|
| All 24 core tables | On `dev`, created by the migrations |
| The 8 tables on each review shard | On `dev`, created by the migrations of the shards |

The code that records booking outcomes and returned money (#120) is on `dev` too, since 1 Jan.

---

## 0. Reference data (exists before anyone signs up)

These tables are filled at setup and then mostly read.

- **country**: every country a customer can pick as residence (VN, AU, TW…). The registration dropdown reads it through `GET /countries`.
- **city**: CP's copy of PP's city list, *pp_city* (`VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL` …), 20 cities loaded by our migrations and fetched from PP at every start of the backend. PP owns the list, because providers can add branches (*pp_branch*) in new cities. Each city belongs to a **country** and has a time zone such as `Asia/Ho_Chi_Minh`. Events and search use these IDs.
- **currency**: the currency codes with their decimals. Every price in the system is in **USD** (agreed with Team 11 on 22 Dec), and every money column points here, so `7000` is USD 70.00. VND and AUD are also in the reference data but unused.
- **rating_category**: the three review sub-categories SERVICE, FRIENDLINESS, ROOM. Copied onto every review shard.
- **feedback_option**: the 18 preset feedback phrases, 2 per star group (LOW, MID, HIGH) per category, e.g. `ROOM_HIGH_1` "Room was clean and comfortable". Also copied onto every shard.
- **review_shard** and **review_bucket_map**: where the two review databases are, and which of the 128 buckets each one holds. The backend writes both when it starts: buckets 0–63 to shard 0 and 64–127 to shard 1 (see §9).

---

## 1. Sign up and log in

**Liv registers with email and password.** In one transaction (all or nothing):
1. → **account**: her login identity: `email_normalized` and `phone_e164` (both unique, so either finds exactly one account), `password_hash`, `auth_method = LOCAL`, `role = CUSTOMER`, `status = PENDING_ACTIVATION`.
2. → **customer**: her profile, sharing the account's ID. Holds `residence_country_code` (→ **country**), birthday, encrypted passport number, and later her avatar.
3. → **activation_token**: only a hash of the emailed link, with an expiry time.

**She clicks the activation link:**
- **activation_token** gets `consumed_at`, so the link can't be reused.
- **account** becomes `ACTIVE`, with `activated_at` set.

**Or she signs up with Google:**
- Google sends her browser back to CP with a one-time code (`sso-state:{state}` in **Auth Redis** proves it is the same browser). CP checks it with Google and keeps a one-time sign-in ticket in **Auth Redis** (`sso-ticket:{ticket}`, 10 minutes) until the frontend uses it.
- She is asked for the details Google does not give (phone number, country, birthday).
- → **account** with `auth_method = SSO`, no password, and the phone number she typed in.
- → **sso_identity**: links the account to Google's ID for her (the `sub` claim), not to her email.

**She logs in:**
- CP reads **account** and checks the password.
- Wrong attempts are counted in **Auth Redis** (`login-fail:{account_id}`). After 5 in 60 seconds a lock key is set (`login-lock:{account_id}`), and the account is locked for 15 minutes. A second counter (`login-source:{source}`) limits how often one address may try.
- She gets a short-lived access token (15 minutes), and → **refresh_token**, valid for 7 days. The browser keeps the refresh token in a cookie that JavaScript cannot read; the table keeps only its hash.
- Each refresh replaces the old row; the old row's `replaced_by_id` points to the new one. If an old token is reused, the whole chain is revoked.

**She logs out:** the access token's ID goes into **Auth Redis** (`revoked:{jti}`) until it would have expired anyway, and her **refresh_token** rows for that login session get `revoked_at`, so the session can't be refreshed.

**Admins** are also in **account** (`role = ADMIN`), with no **customer** row.

---

## 2. Profile

- Viewing or editing reads and updates **customer**, plus **account** for the phone number.
- Uploading an avatar: the image is resized, stored in **object storage** (RustFS), and its key saved in `customer.avatar_object_key`.

---

## 3. Search for somewhere to stay

CP writes almost nothing here. It passes Liv's search (city ID, keyword, dates, filters) to PP. PP searches *pp_provider* (hotels), their *pp_branch* properties in that city and their *pp_room* rooms, and CP displays the answer. Each room can carry its Premium package (*pp_discount_package*), shown on the room page. Prices are in USD cents, and the amenities are the four agreed codes: `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`.

- Every request to PP goes over Kafka and → **kafka_request**: `request_id` (sent as `correlationId`), topic `pp.requests`, operation `catalogue.search`, reply topic, attempt count, next retry time.
- When PP's reply arrives with the same `request_id`, the row becomes `REPLIED`.
- Because Liv is waiting on the screen, CP stops after 5 seconds without an answer and says the partner is unavailable. Other requests are sent again after 1, 3 and 9 seconds, with the same `request_id`.

---

## 4. Becoming Premium

1. → **premium_subscription**: `amount_minor = 10000`, currency USD (→ **currency**), `purchase_status = PENDING_PAYMENT`. The client's `Idempotency-Key` is stored as `purchase_key`, so a double-click doesn't create two purchases.
2. → **payment_attempt**: the Stripe checkout page opened for the USD 100, linked to this subscription, with its own idempotency key. It also saves the page's `checkout_session_id` and `checkout_expires_at`, so a retry gets the same page back. **premium_subscription** gets `checkout_opened_at`. As long as that is empty, nobody can have paid, so a new purchase may replace this one after 35 minutes.
3. When Stripe's signed webhook confirms the payment:
   - **payment_attempt** becomes `SUCCEEDED`, with `gateway_payment_ref`.
   - **premium_subscription** becomes `PAID`, with `payment_ref`, `starts_at` (now) and `ends_at` (one year later).
4. If the page expires unpaid, both rows become `FAILED`, and `failure_reason` keeps the cause. One declined card changes nothing: she can try another card on the same page.

"Is Liv Premium?" means "is there a PAID row covering today?". There is no flag to forget to switch off. Renewing adds a new row starting where the last one ends.

When the year is over, an hourly job finds the row and tells her once: → **notification** with `kind = SUBSCRIPTION`, one for the inbox and one by email (see §11), and `expiry_notified_at` is set in the same transaction.

---

## 5. Regional events (Premium only)

**The admin creates the festival:**
- → **regional_event**: `city_id = VN-VTR` (→ **city**), name, location, `starts_at`, `ends_at`, `status = PUBLISHED`, `version = 1`, `created_by_account_id` (→ the admin's **account**).
- Editing or cancelling bumps `version`. Cancelling sets `status = CANCELLED`; the row is never deleted.

**Liv favourites it:**
- → **event_favorite**: her **customer** ID, the **regional_event** ID, and `notify_at`: "now" if the event is ongoing or the 2-month mark has passed, otherwise 00:00 city time on the day before the 2-month mark (start date − 2 calendar months − 1 day, so 12 April → 11 February as in the SRS example). Also `scheduled_event_version`, the event version that date was calculated from.
- If the admin later moves the date, unsent favourites get a new `notify_at` and `scheduled_event_version`.

**When notify_at arrives** (steps 1–3 and the answer of step 4 are built: #136 and #132)**:**
1. A scheduler finds the favourite (not yet sent, time has come) and claims it for 5 minutes (→ **event_favorite** `claimed_until`), so no second scheduler sends it too.
2. CP checks that Liv is still Premium, still has the favourite, and that the event is still published with the same version.
3. CP sends `event.favorited` to PP (→ **kafka_request**, operation `event.favorited`, with the favourite and the event version in `aggregate_key`) asking for the two top-rated hotels in Viet Tri. Once Kafka has stored it, **event_favorite** gets `notified_at`, so it isn't sent again.
4. PP publishes `event.notification` on CP's event topic (`cp.events`). CP finds its request by the `correlationId` (→ **kafka_request**, now `REPLIED`); the favourite and the version come from its `aggregate_key`. While PP is silent, the same message is sent again for about an hour. A repeated answer finds the notice already there (its dedupe key is the favourite and the event version), so Liv gets one.
5. → **notification**, `kind = EVENT`, linked to the **regional_event**, with `favorite_instance_id` pointing to the **event_favorite**.
6. → **notification_suggestion**: two rows (rank 1 and 2), each with a hotel's `provider_id` (→ *pp_provider*), name, logo, rating, nightly price in USD, and the name and type of the room that price is for (`room_name`, `room_type`).
7. → **core_outbox**: the live push to her browser, delivered after the transaction is saved.

**Liv unfavourites:** the **event_favorite** row is deleted. The notification she already got keeps its `favorite_instance_id`, so her history stays intact.

---

## 6. Booking and paying: pay first, then book

**1. Quote.** CP asks PP for the price, sending the hotel's `provider_id` from the search so PP can find its booking shard. PP creates *pp_quote* for the *pp_room*, applying the room's Premium package (*pp_discount_package*) if Liv is Premium. The quote is valid 15 minutes, and the price is in whole USD cents.

**2. CP creates the order:** → **booking_order**, `status = DRAFT`, holding:
- links to **customer**, `provider_id` (*pp_provider*), `room_id` (*pp_room*), `quote_id` (*pp_quote*, unique, so one quote serves one order), `discount_package_id` (*pp_discount_package*, when one applied)
- dates, the property's time zone (from the quote), quantity, adults and children (the database checks rooms ≤ people)
- `guest_name`: who checks in, as she typed it in the booking form
- `membership_at_quote`
- `subtotal_minor`, `discount_minor`, `total_minor` in USD cents (the database checks total = subtotal − discount)
- `room_snapshot`: hotel name, room name and photos as they were at order time

**3. She pays on Stripe's checkout page:** → **payment_attempt** (`PENDING`) linked to the order, with the client's `Idempotency-Key` and `amount_minor = total_minor`. It saves Stripe's `checkout_session_id` and `checkout_expires_at` (the order's `quote_expires_at`), so CP can give a retry the same page and close it at expiry. An attempt that never got a page is closed by a check that runs every 5 minutes.
- **Card declined:** the attempt stays open, and she can try another card on the same page. If the page closes unpaid, `status = FAILED` and `failure_reason` keeps the exact cause; paying again is a new row with a new key.
- **Success:** Stripe's signed webhook sets `SUCCEEDED`, with `gateway_payment_ref`. The order becomes `PAID` and its fields are frozen. The browser coming back from Stripe is never taken as proof.

**4. CP sends the booking to PP:**
- → **booking_command**, `kind = CREATE`, `status = SENT`, written in the transaction that records the payment; the order becomes `SENT` too. Only one CREATE per order is allowed.
- The message is saved in → **kafka_request** in the same transaction, so even after a crash it is still sent.
- It goes over Kafka and → **kafka_request** (operation `booking.create`), linked from `booking_command.request_id`.
- Without a reply it is sent again with the same IDs (after 1, 3 and 9 seconds, then every 60 seconds for up to an hour). Only when we give up, or can't use the answer, does the command become `UNKNOWN`. PP treats a repeat as the same booking, so no duplicate appears.

**5. PP reserves the room:**
- PP creates *pp_booking* and replies with a `booking_ref`. *pp_booking* keeps three of our IDs: `cpOrderId` (→ **booking_order**), `customerId` (→ **customer**) and `paymentRef` (Stripe's reference from **payment_attempt**).
- → **booking_mirror**: CP's copy, with `booking_ref` (→ *pp_booking*), `order_id`, `booking_status = PENDING_APPROVAL`, `partner_version = 1`, `original_payment_ref`.
- **booking_command** becomes `ACCEPTED`; **booking_order** becomes `ACCEPTED`.

**6. The receptionist approves.** PP sends an outcome on the topic `booking.outcome`:
1. → **inbox_message**, recorded once by `outcome_id`.
2. **booking_mirror** becomes `CONFIRMED`, with `confirmed_at`. Applied only if the outcome's version is newer than `partner_version`, so a late, older message can't undo it.
3. → **notification**, `kind = BOOKING`, linked to the **booking_order** and pushed live.
4. → **core_outbox**: a "send confirmation email" job.

**Edge case: rooms gone after payment.**
- PP refuses the booking, so there is no *pp_booking* and no **booking_mirror**.
- **booking_command** becomes `REJECTED` with `failure_code = INSUFFICIENT_AVAILABILITY`; **booking_order** becomes `REJECTED`. A wrong paid amount (`AMOUNT_MISMATCH`) or a payment after the quote expired (`QUOTE_EXPIRED`) goes the same way.
- PP's outcome creates → **return_payout**, pointing to the original **payment_attempt** with **no** `booking_ref`, plus a **notification**.

---

## 7. Cancellation and getting the money back

**Liv cancels:**
- → **booking_command**, `kind = CANCEL` (PR #152). Only one open cancel per order is allowed.
- Sent to PP via **kafka_request**, with the `booking_ref`, our `order_id` (as `cpOrderId`) and the customer id.
- If PP refuses because the first stay day has started, **booking_command** becomes `REJECTED` with `failure_code = CANCELLATION_CLOSED`, and **booking_mirror** stays as it was. → **notification** tells her the cancellation was refused.
- PP cancels *pp_booking*; **booking_mirror** becomes `CANCELLED`, with `cancelled_at` and `cancelled_by = CUSTOMER`.
- If a receptionist cancels instead, PP pushes the outcome through **inbox_message** and the result is `cancelled_by = RECEPTIONIST`.

**The money comes back:**
- The provider issues the payout on its side (*pp_return_payout*). CP keeps a copy: → **return_payout**, `status = PENDING`, linked to the original **payment_attempt** and the **booking_mirror**, with the amount in USD.
- Later messages on the topic `payout.status` set it to `SUCCEEDED` (with `payout_ref`) or `FAILED` (with `failure_reason`), again only if the version is newer.
- Each change → **notification**.
- Only one active payout per payment is allowed, so money can't be returned twice.

---

## 8. "My bookings"

Nothing is written here. The three groups are worked out each time from:
- **booking_order**: dates, total, `room_snapshot` (hotel and room name)
- **booking_mirror**: status
- **return_payout**: payout status
- **review_locator**: "has she reviewed this yet?"

The groups:
- **Pending & Active:** paid, not cancelled, before check-out.
- **Not Reviewed:** confirmed, stay has started, no active **review_locator** row.
- **Past:** reviewed and after check-out. Cancelled and rejected orders also go here.

---

## 9. Writing a review

Reviews live on **shards**: separate databases picked by the hotel's `provider_id`, so all of one hotel's reviews sit together.

How CP finds the right database: `provider_id` → a bucket from 0 to 127 (`sha256(provider_id) mod 128`) → **review_bucket_map** gives the `shard_no` → **review_shard** gives its host, port and database name. Passwords come from the environment, never from a table.

1. CP asks PP for eligibility over Kafka (→ **kafka_request**, operation `booking.eligibility.get`): her booking, confirmed, stay has started.
2. On the hotel's shard:
   - → **provider_review_state**: one row per hotel, created on its first review. Holds `statistics_version`, which goes up on every review change.
   - → **review**: `overall_stars`, comment, `customer_id` (→ **customer** in the core database), `booking_ref` (→ **booking_mirror**), and `eligibility_snapshot`, PP's answer saved as proof. Only one active review per booking is allowed.
   - → **review_score**: exactly 3 rows, one per **rating_category**, each with stars and a computed `star_group` (LOW 1–2★, MID 3★, HIGH 4–5★).
   - → **review_feedback**: 0–2 rows per score, each pointing to a **feedback_option**. The keys force the phrase to match the score's star group, so a 5★ Room score can't carry "Room was dirty".
   - → **review_outbox**: a "tell core about this review" message, saved with the review.
3. A worker delivers it to the core database → **review_locator**: `review_id`, `provider_id`, `shard_no`, **customer**, **booking_mirror**, state `ACTIVE`. Now "my reviews" knows which shards to look in instead of searching all of them.

**Editing:** the request carries the review's `record_version`. A stale version is rejected (409), so two tabs can't overwrite each other. Scores and feedback are replaced; `statistics_version` goes up.

**Deleting**, in one shard transaction:
- → **review_archive**: a full frozen copy of the review, scores and feedback.
- The active rows are removed and `statistics_version` goes up.
- → **review_outbox**; **review_locator** becomes `ARCHIVED`.

---

## 10. Ratings shown on PP

- PP asks CP for a hotel's statistics over Kafka (`rating.stats.get`). Our own provider page gets the same numbers.
- CP reads that hotel's shard: **review**, **review_score**, and **review_feedback** joined to **feedback_option** for the labels.
- CP computes the averages and the percentage per phrase.
- The result is cached for 60 seconds in **Cache Redis** under `rating:{provider_id}:{statistics_version}`. When a review changes, the version changes, so the old cache entry is never used again.

---

## 11. Notifications inbox

- Every **notification** row belongs to exactly one thing: a **regional_event**, a **booking_order** or a **premium_subscription** (the database checks this).
- Each row has a `channel` (IN_APP or EMAIL), `published_at` (when it appeared in the inbox; empty for emails), a `content_snapshot` of what was shown, a `dedupe_key` so the same thing can't notify twice, a `delivery_status`, and `read_at`.
- Event notifications carry their two **notification_suggestion** rows.
- `GET /notifications` lists them, "mark read" sets `read_at`, and the WebSocket pushes new ones live.
- The push and the email both go through **core_outbox**: a timer picks up due rows every 5 seconds. A failed try is repeated after 1, 5, 15 and 60 seconds; after the fifth failure `delivery_status` is `FAILED` and the notice stays in the inbox.

---

## 12. The plumbing tables

These keep CP reliable while talking to PP and the gateway.

| Table | Job | Used in |
|---|---|---|
| **core_outbox** | Saves "do this next" (send an email, push a notification) in the same transaction as the business change. A worker delivers it, so nothing is lost in a crash. Messages to PP are in **kafka_request**. | §2, §5, §6, §11 |
| **inbox_message** | Records each incoming PP message once. A repeat is ignored; the same ID with different content is quarantined. | §5, §6, §7 |
| **kafka_request** | Tracks each Kafka request CP sends: correlation ID, reply topic, retries, backoff. | §3, §5, §6, §7, §9 |
| **review_outbox** | Same job as **core_outbox**, but on each review shard. | §9 |

---

## Checklist: every table and where it appears

| Where it lives | Table | Section |
|---|---|---|
| Core · identity | **account**, **customer**, **activation_token**, **sso_identity**, **refresh_token** | §1, §2 |
| Core · reference | **country**, **city**, **currency** | §0 (+ §1, §4, §5, §6) |
| Core · membership | **premium_subscription** | §4 |
| Core · events | **regional_event**, **event_favorite** | §5 |
| Core · notifications | **notification**, **notification_suggestion** | §5, §6, §7, §11 |
| Core · booking | **booking_order**, **payment_attempt**, **booking_command**, **booking_mirror**, **return_payout** | §4, §6, §7, §8 |
| Core · review routing | **review_shard**, **review_bucket_map**, **review_locator** | §0, §8, §9 |
| Core · integration | **core_outbox**, **inbox_message**, **kafka_request** | §3, §5–§7, §12 |
| Review shard | **provider_review_state**, **rating_category**, **feedback_option**, **review**, **review_score**, **review_feedback**, **review_archive**, **review_outbox** | §0, §9, §10 |
| PP (reference only) | *pp_city*, *pp_branch*, *pp_provider*, *pp_room*, *pp_discount_package*, *pp_quote*, *pp_booking*, *pp_return_payout* | §0, §3, §5, §6, §7 |

24 core + 8 shard = the 32 CP tables on the ERD, plus the 8 PP boxes.

---

## Changes since Milestone 1

The [Milestone 1 version](../../m1_diagram/ERD%20docs/CP-walkthrough.md) is kept as it was submitted. The main differences:

| Change | Where |
|---|---|
| Every price is in USD; there is no AUD or VND rounding any more | §0, §3, §5, §6 |
| **review_shard** and **review_bucket_map** say where each review is stored | §0, §9 |
| **premium_subscription** has `payment_ref`, `failure_reason`, `checkout_opened_at` and `expiry_notified_at` | §4 |
| **notification** has `published_at`, and a refused cancellation is also a notice | §7, §11 |
| Every call to PP goes over Kafka, with fixed resend times | §3, §5, §6, §7, §9 |
| Four amenities instead of seven | §3 |
