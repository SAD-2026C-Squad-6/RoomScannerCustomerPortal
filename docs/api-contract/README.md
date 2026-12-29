# RoomScanner API contract (Customer Portal, Team 12)

| File | What it is |
|---|---|
| [Shared rules](Team12_API_Shared_Rules.md) | Topics, message envelope, resends, IDs, money, codes, errors. Read this first. |
| [External](Team12_API_Contract_External.md) | What CP and PP (Provider Portal, Team 11) ask each other. **This is the contract for the partner (TW-S06).** |
| [Internal](Team12_API_Contract_Internal.md) | CP's own frontend ↔ backend, and Stripe's webhook. |
| [CP–PP Agreement](PP-Agreement/CP-PP-Agreement.md) | The rules both teams agreed, with item numbers. |

**Owner:** Huỳnh Ngọc Tài · **Reviewers:** Trương Kiếm Minh, Nguyen Vo Truong Toan (Edward), Kim Nhật Anh · **Final
version due:** Fri 1 Jan 2027, 18:00.

Older versions are in [docs/archive/api-contract](../archive/api-contract/). They are no longer kept up to date.

## Between the portals (Kafka)

| Operation | Who asks | What it does | Topics | SRS (CP / PP) |
|---|---|---|---|---|
| [`catalogue.search`](Team12_API_Contract_External.md#ep-search) | CP → PP | Providers with free rooms in a city | `pp.requests` → `pp.responses` | CP-SEARCH-S01–M03 / PP-SEARCH-S01–S03, M01, M02, U02 |
| [`catalogue.provider.get`](Team12_API_Contract_External.md#ep-provider-rooms) | CP → PP | One provider's rooms, with the [Premium discount](Team12_API_Contract_External.md#ep-discount) | `pp.requests` → `pp.responses` | CP-SEARCH-S03 / PP-SEARCH-S03, PP-ROOM-U02, PP-DISCOUNT-S01, S02 |
| [`catalogue.cities.list`](Team12_API_Contract_External.md#ep-pp-cities) | CP → PP | PP's city list | `pp.requests` → `pp.responses` | CP-SEARCH-S01, CP-EVENT-S01 / PP-ROOM-S01, PP-EVENT-S01 |
| [`event.favorited` → `event.notification`](Team12_API_Contract_External.md#ep-event-suggestions) | CP → PP | The two best providers for a favourite event | `pp.requests` → `cp.events` | CP-EVENT-M02, M03, U01–U03 / PP-EVENT-S02, M01, U01, U02 |
| [`rating.stats.get`](Team12_API_Contract_External.md#ep-rating-stats) | PP → CP | A provider's rating statistics and comments | `cp.requests` → `cp.responses` | CP-RATING-M03, U01, U02 / PP-RATING-S01, M01, U01 |
| [`booking.eligibility.get`](Team12_API_Contract_External.md#ep-review-eligibility) | CP → PP | May this customer review this stay? | `pp.requests` → `pp.responses` | CP-RATING-S01 / PP-BOOK-S01, PP-RATING-S01 |
| [`booking.quote.create`](Team12_API_Contract_External.md#ep-booking-quote) (7a) | CP → PP | The exact price, valid 15 minutes | `pp.requests` → `pp.responses` | CP-BOOK-S01, CP-MONEY-M01 / PP-DISCOUNT-S01, S02, PP-BOOK-S01 |
| [`booking.create`](Team12_API_Contract_External.md#ep-booking-create) (7c) | CP → PP | A paid booking | `pp.requests` → `pp.responses` | CP-BOOK-S01, S02, CP-MONEY-M01, U01 / PP-BOOK-S01, S02, PP-MONEY-M01 |
| [`booking.cancel`](Team12_API_Contract_External.md#ep-booking-cancel) (7d) | CP → PP | The customer cancels | `pp.requests` → `pp.responses` | CP-MONEY-M02, M03, U03 / PP-MONEY-M02, M03 |
| [`booking.outcome.record`](Team12_API_Contract_External.md#ep-booking-outcome) (7e) | PP → CP | Booking confirmed, cancelled or rejected | `booking.outcome` → `cp.responses` | CP-MONEY-S01, M02, M03, U02 / PP-MONEY-S01, M02, M03 |
| [`payout.status.record`](Team12_API_Contract_External.md#ep-booking-outcome) (7e) | PP → CP | Return payout pending, paid or failed | `payout.status` → `cp.responses` | CP-MONEY-M02, M03, U02 / PP-MONEY-M02, M03 |

## Inside CP (REST and WebSocket)

| Endpoint | What it does | SRS |
|---|---|---|
| [`POST /auth/register`](Team12_API_Contract_Internal.md#ep-register) | Create a local account | CP-REG-S01, S02, M01–M04 |
| [`GET /auth/activate`](Team12_API_Contract_Internal.md#ep-activate) | Activate it from the email | CP-REG-S03 |
| [`POST /auth/activation/resend`](Team12_API_Contract_Internal.md#ep-activation-resend) | Send that email again | CP-REG-S03 |
| [`GET /countries`](Team12_API_Contract_Internal.md#ep-countries) | Countries of residence | CP-REG-S04 |
| [`GET /auth/sso/google`, `GET /auth/sso/google/callback`](Team12_API_Contract_Internal.md#ep-sso-google) | Google sign-in | CP-REG-U01, U02, CP-LOGIN-U01 |
| [`POST /auth/sso/register`](Team12_API_Contract_Internal.md#ep-sso-register) | Register with Google | CP-REG-U01, U02 |
| [`GET /auth/csrf`](Team12_API_Contract_Internal.md#ep-csrf) | CSRF cookie for writes | browser security |
| [`POST /auth/login`](Team12_API_Contract_Internal.md#ep-login) | Sign in with email or phone | CP-LOGIN-S01, S02, M01, M02 |
| [`POST /auth/sso/session`](Team12_API_Contract_Internal.md#ep-sso-session) | Sign in with Google | CP-LOGIN-U01, U02 |
| [`POST /auth/logout`](Team12_API_Contract_Internal.md#ep-logout) | Sign out | CP-LOGIN-M03, M04 |
| [`POST /auth/refresh`](Team12_API_Contract_Internal.md#ep-refresh) | Keep the session | CP-LOGIN-U01, U02 |
| [`GET /customers/me`](Team12_API_Contract_Internal.md#ep-profile-get), [`PUT /customers/me`](Team12_API_Contract_Internal.md#ep-profile-put) | Own profile | CP-PROFILE-S01 |
| [`POST /customers/me/avatar`](Team12_API_Contract_Internal.md#ep-avatar) | Upload an avatar | CP-PROFILE-M01 |
| [`GET /search`, `GET /providers/{providerId}/rooms`](Team12_API_Contract_Internal.md#ep-search-rooms) | Search and room list, answered by PP | CP-SEARCH-S01–S03, M01–M03 |
| [`GET /cities`](Team12_API_Contract_Internal.md#ep-events) | CP's copy of PP's cities | CP-EVENT-S01, CP-SEARCH-S01 |
| [`POST /subscriptions`, `GET /subscriptions/me`](Team12_API_Contract_Internal.md#ep-subscriptions) (5a) | Buy Premium, read the membership | CP-SUB-S01, S02 |
| [`GET /admin/events`, `POST /admin/events`, `PUT /admin/events/{eventId}`](Team12_API_Contract_Internal.md#ep-events) (5b) | Admin: list, create, edit, cancel events | CP-EVENT-S01, U03 |
| [`GET /events`, `GET /events/favorites`](Team12_API_Contract_Internal.md#ep-events) (5b) | Premium: events and favourites | CP-EVENT-S01, M01 |
| [`POST` and `DELETE /events/{eventId}/favorite`](Team12_API_Contract_Internal.md#ep-events) (5b) | Save or remove a favourite | CP-EVENT-M01 |
| [`POST /reviews`, `GET /reviews/me`, `PUT` and `DELETE /reviews/{reviewId}`](Team12_API_Contract_Internal.md#ep-reviews) (6a) | Own reviews | CP-RATING-S01–S04, M01, M02 |
| [`GET /providers/{providerId}/rating-stats`](Team12_API_Contract_Internal.md#ep-provider-rating) | Ratings on the provider page | CP-RATING-M03, U02 |
| [`GET /bookings/me`](Team12_API_Contract_Internal.md#ep-bookings-me) (7f) | My bookings in three groups | CP-BOOK-S02 |
| [`POST /orders`](Team12_API_Contract_Internal.md#ep-orders) (7g) | Quote and draft order | CP-BOOK-S01, S02, CP-MONEY-M01 |
| [`POST /payments`](Team12_API_Contract_Internal.md#ep-payments) (7b) | Pay on Stripe's page | CP-MONEY-S01, M01 |
| [`POST /orders/{orderId}/cancel`](Team12_API_Contract_Internal.md#ep-order-cancel) (7h) | Cancel a booking | CP-MONEY-M02, M03 |
| [`POST /webhooks/stripe`](Team12_API_Contract_Internal.md#ep-stripe-webhook) (7i) | Payment results from Stripe | CP-MONEY-M01, CP-SUB-S01 |
| [`GET /orders/{orderId}`](Team12_API_Contract_Internal.md#ep-order-get) (7j) | One order and its payment | CP-BOOK-S02, CP-MONEY-M01 |
| [`GET /notifications`, `POST /notifications/{notificationId}/read`](Team12_API_Contract_Internal.md#ep-notifications) (9a) | Inbox | CP-EVENT-M03, CP-MONEY-M02, CP-SUB-S02 |
| [`WS /ws/notifications`](Team12_API_Contract_Internal.md#ep-ws-protocol) (9a.1) | Live notifications | CP-EVENT-M03, U02, U03, CP-MONEY-M02 |

## Level, and what we don't build

CP's backend is a **Medium** modular monolith with the **Ultimo** Kafka integration in both directions. It also has
Google sign-in, the event notification two months ahead, and rating reads from one review database only
(CP-RATING-U02, BE-M07). The frontend is Medium.

These Ultimo requirements are left out on purpose:

| Requirement | Why |
|---|---|
| CP-REG-U03, CP-LOGIN-U03, U04, CP-PROFILE-U01, U02 (accounts split over several databases) | Needs account sharding. |
| CP-LOGIN-U06 (login circuit breaker) | Only useful with a separate login service. |
| CP-MONEY-U04 (escrow) | The customer pays directly; returns are separate payouts. |
| BE-U09 (a shared room system between squads) | Needs another squad and shared infrastructure (DEP-U05). |
