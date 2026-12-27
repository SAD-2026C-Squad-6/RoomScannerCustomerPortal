# Viva sheet: Kim Nhật Anh

**Read the [core sheet](00-core-study-sheet.md) first**, especially §5 (frontend), §7 (booking and payment) and §8 (events and notifications). This sheet covers only the rows with your name in the contribution sheet (column M). Your big ones are **the Booking component (Figure 11)**, **the frontend container (Figure 2)** and **the Premium, event and notification tables**.

**Your rows at a glance:**

| Row | Task (card) | You were | Point at |
|---|---|---|---|
| M9 | FE component: Booking (#17) | worker | Figure 11, §4.2 |
| M8 | FE container, with Edward (#15) | worker | Figure 2, §3.1 |
| M6 | Review the shared ERD: Premium, event and notification tables (#3, #23) | reviewer | Figure 1 |
| M15 | Review API contract §5 Premium & events and §9 notifications (#1) | reviewer | reference [8] |
| M10 | Review Edward's Payment component and his parts of the container (#17, #15) | reviewer | Figure 10, §4.1 |
| M14 | Review all 11 wireframe sections against the FE diagrams (#20) | reviewer | reference [9] |
| M17 | Choose the frontend quality-attribute points (#6) | reviewer | §6.4 Frontend |
| M18, M19 | Frontend report parts with Edward; traces (#18, #19) | worker | §3.1, §4, §6.2, Figures 3–5 |
| M22–M24, M29 | Charter review, DoD, shared draw.io file, peer review | reviewer / worker | charter, board |

> **Watch out:** the contribution sheet (row M6) says you reviewed the **Premium, event and notification tables**. Card #3 records that you asked which tables are behind the **payment and review screens**. He may ask about either, so §3 covers both.

---

## 1. Your component diagram: Booking (M9, Figure 11, report §4.2)

**Four UI components, five hooks and four services, grouped by page:**

| Group (page) | UI | Hook | Service → endpoint |
|---|---|---|---|
| **Booking Request** (room detail page) | BookingPanel: dates, rooms, guests, price, request button | **useBookingForm** (form values, rules, number of nights; no API call) · **useBookingQuote** (gets the price, writes the draft) | bookingQuoteService → `POST /orders` (PP's quote + a DRAFT order) |
| **My Bookings · Booking Table** | BookingTable: three groups and a status notice | **useMyBookings** (loads the list; reloads on booking notices) | myBookingsService → `GET /bookings/me` |
| **My Bookings · Booking Card** | BookingCard (one row, with actions) · BookingDetail (modal) | **useCancelBooking** (keeps the error) · **useBookingDetails** | bookingCancelService → `POST /orders/{orderId}/cancel` · bookingDetailService → `GET /orders/{orderId}` |

**The decisions, and the reason for each** (FB1–FB7 in the write-up):
- **FB1, group components by page.** The reader sees which hook and service serve which screen. *Cost:* more boundaries, so the key explains the thick dashed boxes.
- **FB2, two hooks for the form.** Form rules (e.g. rooms ≤ guests, the number of nights) can be tested without a network call, and the quote logic doesn't care how the form looks. *Cost:* BookingPanel uses two hooks.
- **FB3, the booking draft lives in Shared state.** Booking and Payment are separate modules on separate pages, and Shared state hands the draft over without coupling their code.
  - The draft holds the `orderId`, the total, `expiresAt`, and a display copy (room, dates, guests, nights).
  - It is **saved in sessionStorage** so it survives the Stripe redirect.
  - The backend order is the source of truth; the draft is only our reference to it.
- **FB4, the server sorts bookings into groups.** The rules need PP's status, the property's time zone and review data, which only the backend has, so the frontend can't get them wrong. *Cost:* changing a group rule is a backend change.
- **FB5, "My bookings" reloads when a booking notice arrives.** The receptionist decides later, and the list updates without polling. *Cost:* it depends on the Notification module and the socket.
- **FB6, the detail modal loads fresh data** from `GET /orders/{orderId}`. That gives the latest status, the payment status and the exact failure cause, which the list doesn't carry. *Cost:* one more request per open.
- **FB7, cancel keeps its error.**
  - A refused cancel must show why.
  - An accepted cancel is only **REQUESTED** (202). The final result comes later as a notice, so the card shows "cancellation requested" until then.

**Questions he is most likely to ask you:**
- **"What are the three groups exactly?"** The rules are in the data dictionary; the groups are worked out, not stored.
  - **Pending & Active:** paid, not cancelled, before check-out (this includes awaiting approval).
  - **Not Reviewed:** confirmed, the stay has started, no active review yet.
  - **Past:** reviewed and after check-out. Cancelled and rejected orders also go here; that was our decision, because the SRS groups don't cover them.
  - A booking can be in **both** Pending & Active and Not Reviewed during the stay.
- **"Which cancel errors can the card show?"**
  - `CANCELLATION_WINDOW_CLOSED`: the first stay day has started in the **property's** time zone.
  - `NOT_CANCELLABLE`: PP hasn't accepted it yet, it's already cancelled or rejected, or a cancel is already open.
  - `ORDER_NOT_FOUND`.
  - If PP still refuses later (`CANCELLATION_CLOSED`, e.g. the request reached PP just after midnight), the booking keeps its status.
- **"Why is the booking list not in Shared state?"** Only shared data goes in the store. Lists are fetched by the page that shows them, so the store doesn't grow with the number of bookings.
- **"What happens to the form on a page reload?"** The form values are local hook state and are lost. Only the saved draft survives.
- **"Why do Booking and Payment count as related components?"** Booking writes the draft and Payment reads it, then clears it on success. Both are served by the same backend module, so one purchase can be followed across all four sheets.

Deep dive: [FE component write-up](../../diagram/m1_diagram/FE%20docs/FE-component-diagrams.md) §3, §5, §7

---

## 2. The frontend container (M8, Figure 2, report §3.1), with Edward

Know the shell (main file → Main component → Pages; Route config; Security config), the 12 modules, the shared parts and the outside systems. Edward's sheet §2 has the list. Your likely questions:
- **"Is the route guard your security?"** No. Security config only hides pages, using the role and Premium status from Shared state. The backend checks the token, role and Premium on **every** call, and the frontend handles 401 and 403.
- **"How do live notices reach the screen?"**
  1. The Socket client keeps one WebSocket to `/ws/notifications`, using the access token.
  2. It hands each notice to the Notification module, which shows a toast and updates the bell.
  3. The inbox list itself comes from `GET /notifications`.
  4. After a reconnect, it reloads that list, because a push sent while the socket was down is lost.
- **"Where do the ratings on the provider page come from?"** From us: `GET /providers/{providerId}/rating-stats`, served by our Review module from the cache or one shard. It's the same response the Provider Portal gets. Only the rooms and prices come from PP.
- **"Why 12 frontend modules but 6 backend modules?"** The frontend is finer: Search, Provider and Room sit over one backend Search module, and Booking and Payment over one Booking & payment module. Each frontend module still talks to one backend module.

---

## 3. Your data-model review (M6, cards #3, #23)

### 3a. Premium, event and notification tables (as on the contribution sheet)

| Table | What to say |
|---|---|
| `premium_subscription` | One row per USD 100 purchase. **Membership is derived**: a customer is Premium while a PAID row covers today, so there's no flag and no expiry job. `purchase_key` is the Idempotency-Key of `POST /subscriptions`. Only one purchase may wait for payment at a time, and PAID periods can't overlap. A renewal is a new row starting at the last `ends_at` |
| `regional_event` | Created by an admin, in one city (`city_id` from PP's city list). It has `starts_at` and `ends_at` (to tell whether it's ongoing) and a `version` (+1 on every edit; a stale edit gets 409). It is **cancelled, never deleted**, so favourites and old notices keep their reference |
| `event_favorite` | Customer ↔ event (favourites are events, not cities). It stores `notify_at` (the reminder time), `notified_at` (set once sent, so never twice) and `scheduled_event_version` (to spot a time made stale by a date change). The scheduler scans only rows that are due and not yet sent |
| `notification` | One inbox for every notice. `kind` is EVENT, BOOKING or SUBSCRIPTION, and **exactly one subject** is set (event, order or subscription). `channel` is IN_APP or EMAIL; `dedupe_key` stops double notices; `content_snapshot` holds the title, body and the `/search?cityId=…` link; `read_at` is in-app only |
| `notification_suggestion` | At most 2 rows per notice (`rank` 1 or 2): PP's suggested providers, saved as a **snapshot** (name, type, logo, rating, nightly price, room). The inbox shows what the customer was told without calling PP |

**Likely questions:**
- **"The line from `event_favorite` to `notification` is dashed. Why?"** It deliberately isn't a foreign key, so a sent notice stays in the history after the customer removes the favourite.
- **"Why can't a notification have two subjects?"** A check (`exactly one of event / order / subscription`) keeps each notice about one thing, so the screen knows what to show and where to link.

### 3b. Tables behind the payment and review screens (as recorded on card #3)

| Screen | Tables and fields |
|---|---|
| Booking payment result | `payment_attempt.status` + `failure_reason`; `booking_order.status` + `quote_expires_at` (polled through `GET /orders/{orderId}`) |
| Premium result | `premium_subscription.purchase_status` (PENDING_PAYMENT / PAID / FAILED) |
| My bookings and details | `booking_mirror.booking_status`; the cancellation payout in `return_payout.status` |
| Write / edit review | `review` (`overall_stars`, `record_version`, which drives the 409 on a stale edit), `review_score`, `review_feedback`, `feedback_option` (LOW / MID / HIGH star groups) |
| My reviews | `review_locator`: which shard holds each review |
| Provider ratings | `provider_review_state.statistics_version`, the key of the 60-second cache |

**Result of your review:** the FE container needed no change; the Payment and Rating modules already call these endpoints.

---

## 4. API contract §5 and §9 (M15, card #1)

**§5, Premium and events:**
- `POST /subscriptions`:
  - it needs an Idempotency-Key and has no body, because the price is fixed at USD 100;
  - it returns `PENDING_PAYMENT`, `checkoutUrl`, and `checkoutExpiresAt` (30 minutes, Stripe's shortest page);
  - Premium is activated only by Stripe's webhook;
  - `GET /subscriptions/me` shows the tier, the dates and the last purchase.
- `POST` / `PUT /admin/events` are admin only; PUT needs the current `version`. `GET /events` and favouriting are **Premium only** (`403 PREMIUM_REQUIRED`).
- Favouriting twice returns the existing favourite. The response includes `notifyAt`, e.g. `2027-02-10T17:00:00Z`, which is 11 Feb 00:00 in Vietnam.
- **Event suggestions (5c, Kafka):**
  - CP sends `event.favorited` (event, city, customer) at `notify_at`;
  - PP answers on `cp.events` with `event.notification`: the event echoed back plus the **top 2 providers** (highest rating; a tie goes to the one with more reviews), each with the price per night and the room it's for;
  - CP builds the search link itself.
- **Premium discount (5d):** there's no separate call. It comes inside the room details, for **display only**. The charged price always comes from PP's quote. One package per room, and packages don't stack.

**§9, notifications:**
- `GET /notifications` is paged, with an unread filter. `POST /notifications/{id}/read` returns 204, and only works on your own notices.
- `WS /ws/notifications` is connected with the access token and pushes `{ "type": "notification.created", ... }`.
- **Emails** need no endpoint: the backend sends only "booking confirmed" and "Premium expiring". Event suggestions are in-app only.
- Fields per kind: an EVENT notice has `event`, `suggestions` and `searchLink`; a BOOKING notice has the order, `bookingRef`, the booking status and the payout status; a SUBSCRIPTION notice has `activeTo`.

**Likely question: "Why is the reminder time worked out by CP and not PP?"**
- CP owns the favourites and the Premium check, so CP decides *when*: midnight city time, 2 months − 1 day before the start.
- PP decides *who* to suggest and publishes straight away. PP runs no scheduler.
- This was agreed with Team 11 (agreement §7).

---

## 5. Your reviews of Edward's work (M10, M14, M17)

- **Payment component (M10).** You checked PaymentPage and the checkout hook, the redirect to Stripe, PaymentResult and the status polling, and clearing the draft, against contract §7b and §7j. Be able to explain:
  - **the Idempotency-Key rule:** "Back to payment" uses the **same** key, which opens the same Stripe page; "Try again" after a failure uses a **new** key.
  - **the polling:** every 2 s for 30 s, then every 5 s, for at most 2 min, then "Check again"; it pauses while the tab is hidden.
  - **why the draft is cleared only on success:** so "Try again" works without a new quote, until `expiresAt`.
  - **where the Idempotency-Key is kept:** our plan is `usePaymentCheckout`, next to the draft in sessionStorage. M1 left this open. **Agree this answer with Edward before Wednesday.**
- **Wireframes (M14).** You checked all 11 sections against the FE container and component diagrams: the screens, their states, and the data shown per module. Know the five payment-result states (Edward's sheet §3). An example of the kind of check you did: every booking screen state must have a status that `GET /bookings/me` or `GET /orders/{orderId}` actually returns.
- **Frontend quality attributes (M17).** Edward wrote 2 advantages and 2 limitations per attribute, and **you chose one of each** for the report (the table is in Edward's sheet §4).
  - **Your rule:** keep the point with the most concrete example tied to our design, such as `useBookingForm`, `bookingDraft`, the 2 s / 5 s polling or sessionStorage.
  - If he asks "why this one?", answer with that rule and the example.

---

## 6. Report, traces and teamwork (M18, M19, M22–M24)

- **You and Edward wrote the frontend parts:** §3.1, §4, §6.2.
- **Traces:** know **FE Trace 1 (search, book and pay)** box by box; your Booking module starts it. Also know FE Trace 2. One known error in FE Trace 2, step 4: the notice's link opens **our Search page with the event's city** (`/search?cityId=…`), not the Provider module. That link is in the `notification` table you reviewed (`content_snapshot`).
- **The shared draw.io file (M24).** You set up the one file that holds every diagram (ERD, containers, components). The charter's rule: **one editor at a time**; save and close before handing it over.
- **Charter and DoD:** you reviewed the charter and checked your own rows. The DoD is six checks on every card (see the core sheet).

---

## 7. Self-test (answer out loud, no notes)

1. Point at every box on Figure 11 and say what it does and which endpoint it calls.
2. Why two hooks for the booking form?
3. What's in the booking draft, where is it kept, and who clears it?
4. What are the three booking groups, and why does the server work them out?
5. A customer cancels on the morning of the first stay day. What does the card show?
6. Explain `event_favorite.notify_at` and `notified_at`. Work out the reminder for a 12 April event.
7. What does a notification look like for an EVENT notice, and why are the suggestions snapshots?
8. Why is Premium derived instead of stored as a flag?
