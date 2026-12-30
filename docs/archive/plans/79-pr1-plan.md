# Orders and My Bookings (#79 PR 1) Implementation Plan

> **Archived 30 Dec 2026.** Everything in this plan is built (PR #114). The design is still in
> [79-orders-and-bookings.md](../../plans/backend/79-orders-and-bookings.md).

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** `POST /orders` (quote → checked DRAFT order), `GET /orders/{orderId}` and `GET /bookings/me` in the `bookingpayment` module, against the partner stub.

**Architecture:** A JPA entity saves the order; one `JdbcTemplate` query per view reads order + mirror + latest payment + latest payout as a flat row; status, payment and group rules are plain Java classes with unit tests.

**Tech Stack:** Spring Boot 4, Java 25, Spring Data JPA, JdbcTemplate, PostgreSQL 17 (Testcontainers), JUnit 5, AssertJ, MockMvc.

**Spec:** [79-orders-and-bookings.md](../../plans/backend/79-orders-and-bookings.md); contract Internal 7f, 7g, 7j (`docs/api-contract/Team12_API_Contract_Internal.md` l.1373–1708).

## Global Constraints

- Branch `feature/79-tai-orders-bookings` from `dev`; PR into `dev` with "Part of #79"; reviewers Kiếm Minh and Edward.
- **No commits or pushes until Liv says so.** Each task ends with "tests pass", not a commit.
- No Claude co-author line in commits or the PR.
- Only `shared` and other modules' `api` packages are imported from outside `bookingpayment`.
- `LEARN:` comments may be added for Liv; they are removed before the first commit.
- Run tests: `cd backend; JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-25.0.2.10-hotspot" ./mvnw -B verify` (Docker Desktop running).
- Error codes: 400 `VALIDATION_FAILED`, 404 `ORDER_NOT_FOUND`, 502 `PARTNER_UNAVAILABLE`, partner errors pass through. No customer → 401 `ACCESS_TOKEN_INVALID` _(my call: the contract's code for a bad token)_.
- Seed customers: A1 Liv `10000000-0000-4000-8000-000000000001` (Standard), A2 `…000000000002` (Premium in `DevPremiumStub`). Seed order ids `40000000-0000-4000-8000-0000000000NN` (B1–B13).

## Review Focus

1. **Tests that write orders must not leave rows behind**: `SeedDataTest` counts 46 orders in the same database. Write tests run `@Transactional` (rolled back). → Task 4.
2. **A malformed `orderId` in the path** (`/orders/abc`) must be 404 `ORDER_NOT_FOUND`, not 400 or 500. → Task 5.
3. **Check-out day itself**: on the check-out date the stay is over (not Pending & Active). → Task 2.
4. **An ACCEPTED order whose mirror is missing** shows `AWAITING_PP` and does not crash. → Task 2.
5. **A Premium customer on a room without a package** gets no discount and the quote checks still pass (discount 0, no policy). → Task 3.

---

### Task 1: Names in the partner quote

**Files:**
- Modify: `backend/src/main/java/com/roomscanner/cp/shared/partner/PartnerClient.java` (record `Quote`)
- Modify: `backend/src/main/java/com/roomscanner/cp/shared/partner/StubPartnerClient.java` (`quote`)
- Test: `backend/src/test/java/com/roomscanner/cp/shared/partner/StubPartnerClientTest.java`

**Interfaces:**
- Produces: `record Quote(String quoteId, String roomId, String providerId, String providerName, String roomName, String roomType, List<String> images, String timeZone, int nights, int availableQuantity, Price price, DiscountPolicy discountPolicy, Instant expiresAt)`

- [x] **Step 1: Failing test** `quoteCarriesTheNamesForTheOrderCopy`: quote `room-bondi-double` (STANDARD) → `providerName` "Bondi Coast Suites", `roomName` "Double Bed", `roomType` "DOUBLE", `images` = `["https://cdn.roomscanner.example/rooms/room-bondi-double.jpg"]`.
- [x] **Step 2:** run `./mvnw -B test -Dtest=StubPartnerClientTest` → compile failure.
- [x] **Step 3:** add the four fields to `Quote` (Javadoc: contract change of 21 Dec, asked of Team 11 at contract lock 2); the stub fills them from `provider.name()`, `room.name()`, `room.roomType()` and the same image URL `providerRooms` uses.
- [x] **Step 4:** run again → PASS (all existing stub tests too).

### Task 2: Status, payment and group rules (plain Java)

**Files:**
- Create: `backend/src/main/java/com/roomscanner/cp/bookingpayment/service/BookingStatus.java`
- Create: `backend/src/main/java/com/roomscanner/cp/bookingpayment/service/BookingGroups.java`
- Test: `backend/src/test/java/com/roomscanner/cp/bookingpayment/service/BookingStatusTest.java`, `BookingGroupsTest.java`

**Interfaces:**
- Produces: `final class BookingStatus` with `static String of(String orderStatus, String mirrorStatus)` (mirror may be null) and `static String payment(String latestAttemptStatus)` (null → `NOT_STARTED`).
- Produces: `final class BookingGroups` with `enum Group { PENDING_ACTIVE, NOT_REVIEWED, PAST }` and `static Set<Group> of(String status, LocalDate checkIn, LocalDate checkOut, boolean reviewed, LocalDate today)`; `static LocalDate today(Clock clock, String timeZone)`.

- [x] **Step 1: Failing tests** (`@ParameterizedTest` with `@CsvSource`):
  - `of`: DRAFT→DRAFT; PAID, SENT, UNKNOWN→AWAITING_PP; REJECTED→REJECTED; ACCEPTED+PENDING_APPROVAL/CONFIRMED/CANCELLED→same; ACCEPTED+null→AWAITING_PP; unknown stored status → `IllegalStateException`.
  - `payment`: null→NOT_STARTED; CREATED, PENDING, UNKNOWN→PENDING; SUCCEEDED, FAILED→same.
  - groups with today = 2026-12-21:
    - CANCELLED / REJECTED, any dates → {PAST}
    - AWAITING_PP, PENDING_APPROVAL, check-out 12-25 → {PENDING_ACTIVE}; check-out 12-21 (today) → {PAST}
    - CONFIRMED 12-24→12-26, no review → {PENDING_ACTIVE}
    - CONFIRMED 12-20→12-23, no review → {PENDING_ACTIVE, NOT_REVIEWED}; reviewed → {PENDING_ACTIVE}
    - CONFIRMED 12-18→12-21, no review → {NOT_REVIEWED}; reviewed → {PAST}
  - `todayUsesTheHotelTimeZone`: clock `2026-12-21T14:30:00Z`; `today(clock, "Australia/Sydney")` = 12-22, `today(clock, "UTC")` = 12-21; CONFIRMED 12-20→12-22 unreviewed with the Sydney date → {NOT_REVIEWED}.
- [x] **Step 2:** run `-Dtest='Booking*Test'` → compile failure.
- [x] **Step 3:** implement. Rules from spec §5: Pending & Active while `today < checkOut`; Not Reviewed for CONFIRMED when `today >= checkIn` and not reviewed; CONFIRMED after check-out and reviewed → PAST.
- [x] **Step 4:** run → PASS.

### Task 3: `OrderService` — request checks, quote checks, save

**Files:**
- Create: `bookingpayment/repository/BookingOrder.java` (entity on `booking_order`), `bookingpayment/repository/BookingOrderRepository.java`
- Create: `bookingpayment/dto/CreateOrderRequest.java`, `OrderResponse.java`, `PriceResponse.java`
- Create: `bookingpayment/service/OrderService.java`
- Test: `backend/src/test/java/com/roomscanner/cp/bookingpayment/service/OrderServiceTest.java` (Mockito: fake `PartnerClient`, mocked `BookingOrderRepository`, `ObjectProvider<PremiumApi>`)

**Interfaces:**
- Consumes: `PartnerClient.quote` and `Quote` (Task 1); `PremiumApi.tierOf(UUID) -> MembershipTier`.
- Produces:
  - `record CreateOrderRequest(@NotBlank String providerId, @NotBlank String roomId, @NotNull LocalDate checkIn, @NotNull LocalDate checkOut, @NotNull @Min(1) Integer quantity, @NotNull @Min(1) Integer adults, @NotNull @Min(0) Integer children)`
  - `record PriceResponse(Money subtotal, Money discount, Money total)`
  - `record OrderResponse(UUID orderId, String status, String providerId, String providerName, String roomId, String roomName, LocalDate checkIn, LocalDate checkOut, int nights, int quantity, int adults, int children, String timeZone, String membershipAtQuote, PriceResponse price, Instant expiresAt)` (7g field order)
  - `OrderService.create(UUID customerId, CreateOrderRequest request) -> OrderResponse`
  - `interface BookingOrderRepository extends JpaRepository<BookingOrder, UUID>` with native `boolean currencyExists(String code)` (`select exists(select 1 from currency where code = :code)`).
  - Entity: every `booking_order` column; `currency` with `@JdbcTypeCode(SqlTypes.CHAR)`; `roomSnapshot` a `String` with `@JdbcTypeCode(SqlTypes.JSON)`; `created_at`/`updated_at` `insertable = false, updatable = false`; id set in Java (`UUID.randomUUID()`).

- [x] **Step 1: Failing tests:**
  - `savesADraftFromTheQuote`: STANDARD, good quote → saved entity has status DRAFT, the quote's id/expiry/time zone/prices, `membershipAtQuote` STANDARD, no package; `roomSnapshot` JSON has the four names; response matches.
  - `premiumGetsThePackage`: PREMIUM, discount 4900 AUD + policy `pkg_seed_p4_10` v1 → package id/version saved.
  - `noPremiumModuleMeansStandard`: `ObjectProvider.getIfAvailable()` returns null → the quote request says STANDARD.
  - `crossFieldChecks`: checkOut == checkIn → 400 VALIDATION_FAILED with detail field `checkOut`; quantity 3 with adults 1 + children 1 → detail field `quantity`; partner never called.
  - `badQuoteIsRefused` (parameterized, each → 502 PARTNER_UNAVAILABLE, nothing saved): other roomId; other providerId; mixed currencies; currency `EUR` (`currencyExists` false); total ≠ subtotal − discount; total 0; discount > 0 without policy; STANDARD customer with discount; STANDARD with a policy and 0 discount; blank `providerName`; null `images`.
  - `premiumOnARoomWithoutAPackage` (Review Focus 5): PREMIUM, discount 0, no policy → saved.
  - `partnerErrorsPassThrough`: partner throws 409 INSUFFICIENT_AVAILABILITY → same exception, nothing saved.
- [x] **Step 2:** run `-Dtest=OrderServiceTest` → compile failure.
- [x] **Step 3:** implement. Map `MembershipTier` → `PartnerClient.Tier` by name. Build the snapshot JSON with the app's Jackson `ObjectMapper`. A failed quote check logs a warning naming the failed rule and the quote id, then throws `ApiException(HttpStatus.BAD_GATEWAY, "PARTNER_UNAVAILABLE", …)`. No `@Transactional` around the partner call; the save is the only write.
- [x] **Step 4:** run → PASS.

### Task 4: `POST /orders` end to end

**Files:**
- Create: `bookingpayment/controller/OrderController.java`, `bookingpayment/controller/CurrentCustomer.java` (package-private helper: `static UUID of(Principal)`; null → 401 `ACCESS_TOKEN_INVALID`)
- Test: `backend/src/test/java/com/roomscanner/cp/bookingpayment/controller/OrderFlowTest.java`

**Interfaces:**
- Consumes: `OrderService.create` (Task 3).
- Produces: `POST /orders` → 201 `OrderResponse`. `CurrentCustomer.of(Principal) -> UUID`, reused by Task 5.

- [x] **Step 1: Failing tests** — `@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("dev") @Import(TestcontainersConfiguration.class) @Transactional` (Review Focus 1); requests use `.principal(() -> "<customer id>")`; dates `LocalDate.now().plusDays(30)` → `+32`:
  - `standardCustomerGetsADraft`: A1, `room-harborview-twin` → 201, `status` DRAFT, `membershipAtQuote` STANDARD, `price.discount.amount` 0, `providerName` "Harborview Hostel"; one new `booking_order` row with status DRAFT for A1.
  - `premiumCustomerGetsTheTenPercentPackage`: A2, `room-bondi-double`, 2 nights, quantity 1 → subtotal 49000, discount 4900, total 44100 AUD, `membershipAtQuote` PREMIUM.
  - `soldOutRoomIs409`: `room-last-one`, quantity 2, adults 2 → 409 INSUFFICIENT_AVAILABILITY; no new row.
  - `invalidBodyIs400`: quantity 0 → 400 VALIDATION_FAILED.
  - `noCustomerIs401`: no principal, dev filter not applied by MockMvc request from non-loopback (`with(r -> { r.setRemoteAddr("10.0.0.1"); return r; })`) → 401 ACCESS_TOKEN_INVALID.
- [x] **Step 2:** run `-Dtest=OrderFlowTest` → FAIL (404 no endpoint).
- [x] **Step 3:** implement `OrderController`: `@PostMapping("/orders") @ResponseStatus(HttpStatus.CREATED)`, `@Valid @RequestBody`, `Principal`.
- [x] **Step 4:** run → PASS; also `-Dtest=SeedDataTest` still PASS.

### Task 5: `GET /orders/{orderId}` and `GET /bookings/me`

**Files:**
- Create: `bookingpayment/repository/BookingReadRepository.java` (JdbcTemplate) with `record BookingRow`
- Create: `bookingpayment/dto/BookingSummary.java`, `OrderDetail.java`, `MyBookingsResponse.java`
- Create: `bookingpayment/service/BookingReadService.java`, `bookingpayment/controller/BookingController.java`; add `GET /orders/{orderId}` to `OrderController`
- Test: `bookingpayment/service/BookingReadServiceTest.java` (unit, fixed clock), `bookingpayment/controller/BookingReadFlowTest.java` (seed)

**Interfaces:**
- Consumes: `BookingStatus`, `BookingGroups` (Task 2); `CurrentCustomer.of` (Task 4).
- Produces:
  - `record BookingRow(UUID orderId, String providerId, String providerName, String roomName, LocalDate checkIn, LocalDate checkOut, int quantity, long totalMinor, String currency, String orderStatus, String propertyTimeZone, Instant quoteExpiresAt, String bookingRef, String mirrorStatus, String payoutStatus, String paymentStatus, String failureReason)`
  - `BookingReadRepository.findForCustomer(UUID customerId) -> List<BookingRow>`, `findOne(UUID orderId, UUID customerId) -> Optional<BookingRow>`. One SQL: `booking_order` LEFT JOIN `booking_mirror`; LATERAL latest `payment_attempt` by `created_at DESC`; LATERAL latest `return_payout` (through `payment_attempt.order_id`) by `updated_at DESC`; names from `room_snapshot->>'providerName'` / `'roomName'`. _(My call: the CREATE command isn't read; the stored order status already covers it.)_
  - `record BookingSummary(UUID orderId, String bookingRef, String providerId, String providerName, String roomName, LocalDate checkIn, LocalDate checkOut, int quantity, Money total, String status, String returnPayoutStatus, UUID reviewId)` (7f)
  - `record OrderDetail(` the same twelve fields `, String paymentStatus, String failureReason, Instant expiresAt)` (7j)
  - `record MyBookingsResponse(List<BookingSummary> pendingActive, List<BookingSummary> notReviewed, List<BookingSummary> past)`
  - `BookingReadService.myBookings(UUID customerId) -> MyBookingsResponse`, `order(UUID customerId, String orderId) -> OrderDetail`

- [x] **Step 1: Failing unit tests** (`BookingReadServiceTest`, mocked repository, `Clock` fixed at 2026-12-21T12:00Z):
  - drafts are left out of `myBookings`;
  - one CONFIRMED row during its stay appears in both `pendingActive` and `notReviewed`;
  - sorting: Pending & Active by check-in ascending; Not Reviewed and Past by check-out descending;
  - `failureReason` is null unless the payment is FAILED;
  - `order` with `"abc"` → 404 ORDER_NOT_FOUND without calling the repository (Review Focus 2); unknown UUID → 404.
- [x] **Step 2: Failing seed tests** (`BookingReadFlowTest`, `@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("dev")`, principal A1):
  - `GET /bookings/me`: `pendingActive` = B2, B3, B4, B6, B7 (as `orderId`s); `notReviewed` = B8, B9, B10 (no review module yet); `past` = B5, B11, B12; B1 nowhere; B5 `returnPayoutStatus` PENDING, B12 FAILED; B6 status PENDING_APPROVAL, B2 AWAITING_PP; every `reviewId` null.
  - `GET /orders/40000000-0000-4000-8000-000000000001` → status DRAFT, `paymentStatus` FAILED, `failureReason` "card_declined: insufficient_funds", `bookingRef` null.
  - `GET /orders/40000000-0000-4000-8000-000000000007` → CONFIRMED, `bookingRef` "bkg_seed_b07", `paymentStatus` SUCCEEDED, `failureReason` null.
  - `GET /orders/40000000-0000-4000-8000-000000000013` (A2's) → 404 ORDER_NOT_FOUND; `/orders/not-a-uuid` → 404.
- [x] **Step 3:** run both → FAIL.
- [x] **Step 4:** implement repository, service (injects `Clock`; add a `Clock.systemUTC()` bean in `bookingpayment` config only if none exists), DTO mapping and `BookingController` (`@GetMapping("/bookings/me")`), plus `@GetMapping("/orders/{orderId}")` taking the id as `String`.
- [x] **Step 5:** run both → PASS.

### Task 6: Full check and hand-over

- [x] **Step 1:** `./mvnw -B verify` → BUILD SUCCESS, 0 failures.
- [x] **Step 2:** run the app (`spring-boot:run` with `dev`) and call the three endpoints by hand; record the outputs for the PR description.
- [x] **Step 3:** give Liv the diff with file links and the PowerShell commands to run the same checks. Wait for her "commit".
- [x] **Step 4 (after Liv says so):** remove `LEARN:` comments, commit `feat(backend): #79 orders and My Bookings (PR 1)`, push, open the PR into `dev` (Part of #79; reviewers Minh and Edward; run commands in the description).
