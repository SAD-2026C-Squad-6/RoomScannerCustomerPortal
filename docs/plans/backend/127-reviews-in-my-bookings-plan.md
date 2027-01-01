# Reviews in My Bookings, and "may this customer review?" (#127): design and plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Card:** #127 · **Owner:** Ngọc Tài · **Reviewer:** Kiếm Minh · **Due:** Mon 28 Dec
**Status:** D1 – D7 approved by Tài on 25 Dec, built the same day. §4 lists what was decided while building and after Minh's review (27 Dec).

**Goal:** My Bookings shows which stays are already reviewed, and the review module can ask Team 11 whether a customer may review a booking.

**Architecture:** two separate questions between Booking & payment and Review, each through the other module's `api` package. The booking read service asks Review "which of these bookings have a review?". Review asks Booking & payment "may this booking be reviewed?", which goes to Team 11 through `PartnerClient`.

**Tech stack:** Spring Boot 4.2, Java 25, Spring Kafka, `JdbcTemplate` / `JdbcClient`, PostgreSQL and Kafka in Testcontainers, JUnit 5.

**Spec:** `docs/plans/review/36-rating-read-plan.md` §6 (the lookup); contract 7f, 7j and 6a (`Team12_API_Contract_Internal.md`) and 6c (`Team12_API_Contract_External.md`), as in PR #116; `37-kafka-topics-freeze.md` §5 (PR #66); `33-payment-port.md` §3.

**Built on:** PR #152 and PR #99 (the review module), both merged into this branch. It merges after them. **No new tables or columns.**

---

## 1. What happens

**My Bookings (`GET /bookings/me`) and one order (`GET /orders/{id}`)**
1. We read the customer's bookings from our own tables, as today.
2. For the confirmed stays that have started, we ask Review once: "which of these have a review?"
3. A reviewed booking gets its `reviewId` and leaves **Not Reviewed**. After check-out it moves to **Past**.

**Writing a review (built by Minh in #125)**
1. Review calls `BookingPaymentApi.checkReviewEligibility(customerId, bookingRef)`.
2. We send `booking.eligibility.get` to Team 11 and wait at most 5 s.
3. A yes must also fit our own confirmed booking (same customer, hotel, check-in day and time zone, `ReviewEligibilityService` of #99). Otherwise it doesn't count.
4. Review gets the answer unchanged, checks the rest, and saves the review with it.

## 2. Decisions (approved by Tài, 25 Dec)

| # | Decision | Why |
|---|---|---|
| **D1** | **#127 also gets the question to Team 11** ("may this customer review this booking?"). Card size 1 → 2. | No card has it: #117 lists search, rooms, quote and booking, and #120 has cancelling. Without it, no review can be saved in #125. It is one more question over a link that already works. |
| **D2** | **It becomes a method of `BookingPaymentApi`.** Minh's draft #99 then drops its own `BookingEligibilityApi`. | `33-payment-port.md` and the Milestone 2 diagrams already show it there. The answer has the same fields as Minh's, so #99 changes only a few lines. This closes the open item "one name for the review check". |
| **D3** | **Minh's six interface files from #99 are copied here unchanged.** Until #125 merges, no booking counts as reviewed. | My Bookings can be finished now. Git accepts the same file from two branches without a conflict. Before #125 nobody can write a review, so "none" is true. |
| **D4** | **We ask Review only about stays that have started** (the hotel's date), that have a `bookingRef`, and that don't wait for the provider any more. | A review can't exist earlier. So the page after a payment never depends on the review databases. |
| **D5** | **If the review data can't be read, the answer is `503 REVIEW_READ_UNAVAILABLE`,** not "not reviewed". | Agreed in #36. Otherwise a reviewed stay would ask for a review again. The cost: with a review database down, a customer with a started stay can't open My Bookings. The contract doesn't list this error yet, so it goes into PR #116. |
| **D6** | **The stub answers from the bookings in our own database.** | Its own memory is empty after a restart and never knew the seeded bookings. This way "Write review" works for the seeded past stays. |
| **D7** | **One PR, two commits:** first My Bookings, then the question to Team 11. | One review for Minh instead of two. |

**Approaches considered** for knowing what is reviewed

| | Approach | Trade-off |
|---|---|---|
| **A (chosen)** | Ask Review on every read, in groups of at most 100 | Always right, also just after writing or deleting a review. Needs the review databases to be up |
| B | Read `review_locator` in our core database | Faster, but it is filled a moment later and belongs to Review. #36 ruled it out |
| C | Save a "reviewed" mark on the booking | Two places to keep the same; a deleted review would need a message back |

## 3. Rules

**Groups** (`BookingGroups` already has them; only `reviewed` was always false)

| Confirmed booking | Not reviewed | Reviewed |
|---|---|---|
| Before check-in | Pending & Active | cannot happen |
| During the stay | Pending & Active and Not Reviewed | Pending & Active |
| From check-out day | Not Reviewed | Past |

A cancelled or refused booking stays in Past. A deleted review counts as no review.

**Team 11's answer to "may this booking be reviewed?"**

| Team 11 | `checkReviewEligibility` | What Review tells the customer (#125, contract 6a) |
|---|---|---|
| `eligible: true` or `false` with a reason | the answer, unchanged | saves the review, or `403 REVIEW_NOT_ELIGIBLE` |
| `NOT_FOUND` | `404 NOT_FOUND` | `404 NOT_FOUND` |
| no answer in 5 s | `504 PARTNER_TIMEOUT` | `504 PARTNER_TIMEOUT` |
| down, another error, or a field is missing or has the wrong type | an `ApiException` with another code | `502 REVIEW_ELIGIBILITY_UNAVAILABLE` |
| a yes that doesn't fit our own booking, or the review module isn't running (no `reviews` profile) | `502 REVIEW_ELIGIBILITY_UNAVAILABLE` | the same |

- The message key is `bookingRef` (#37 §5). An unanswered question is resent 3 times and then dropped, like a search.
- A `bookingRef` that is blank, has `\u0000` or is longer than 64 characters gets `404 NOT_FOUND` without asking Team 11. The 64 are counted as the database counts them (an emoji is one), the same as in the review form.
- The stub's reasons, checked in this order: another customer's booking `NOT_OWNER`, cancelled `BOOKING_CANCELLED`, not confirmed `NOT_CONFIRMED`, before check-in at the hotel `STAY_NOT_STARTED`.

## 4. Decided while building

- **One class instead of two for the stub's bookings (Task 3).** `SavedBookingsRepository` implements `SavedBookings` itself; a service in between would only pass the call on.
- **`BookingReadService` takes the app's `Clock`,** like the other services, instead of making its own. So the groups and the question to Review always use the same "today".
- **An answer from Team 11 must have all eight fields of the contract (6c), each with the right type** (Minh's reviews, 27 Dec). `eligible` must be a JSON `true` or `false`: our JSON library would also turn the text `"true"` or the number `1` into `true`. `reason` may be `null`, as it is for a yes, but may not be left out, because Review couldn't tell the two apart. What the values say (right booking, right customer, known reason) is checked by Review, because Review saves it. #99 already does this.
- **Two values are checked before the answer reaches our database** (28 Dec, Minh's review): the time zone must be a known IANA name, and a year has four digits. Java also reads the year `+10000`, which turned an unusable answer into "you may not review yet"; PostgreSQL can't read a time zone with a zero character, which looked like a fault of our own. Both are now an unusable answer from Team 11 (`502 REVIEW_ELIGIBILITY_UNAVAILABLE`).
- **A field that is there twice makes a message unusable** (28 Dec, Minh's review). JSON allows it, and our reader would silently keep the last one, so `"eligible": false, "eligible": true` was a yes. The check is in `PartnerMessages.read`, so it holds for every message from Team 11. If the envelope itself has a field twice, we close no request, because with two `correlationId`s it could be the wrong one.
- **Team 11 gets an answer when only `data` has a field twice** (29 Dec, Minh's review). The envelope is fine then, so we know whom to answer, and silence would make them send it again and again. Booking and payout news is set aside with the whole message as it came, so a person sees both values, and gets `INVALID_REQUEST` with the field's name. A rating request gets the same answer, and since 30 Dec (Minh's review) an identical resend gets the same saved reply, like every other rating reply. Neither value is ever used, and a corrected message may keep its `outcomeId`, or its `messageId` for a rating request. The corrected rating request must also have the first `correlationId` and key (30 Dec, Minh's next review): with others it is refused, and the real correction still counts. An envelope with a field twice still gets no answer.
- **A booking that waits for the provider is never asked about** (found in the review). Without this, a stay booked for today could show an error right after paying when a review database is down. A cancelled booking is still asked about: the provider can cancel after the customer wrote a review.
- **Any problem Review reports becomes `503 REVIEW_READ_UNAVAILABLE`,** also a question it refuses. The log has the exact code.
- **#99 is merged into this branch (27 Dec),** so both parts are tested together. There is one `PartnerClient.Eligibility` and one `reviewEligibility`, without a default. `BookingPaymentService` is the one of #99: it calls `ReviewEligibilityService`, which asks Team 11 and then compares a yes with our own booking.
- **The review module only runs with the `reviews` profile.** Without it the app still starts, no booking counts as reviewed, and "may review?" is `502 REVIEW_ELIGIBILITY_UNAVAILABLE`.
- **With only the stub a review can be written too** (D6): the stub answers from our bookings, so its yes fits them. `ReviewFlowTest` proves it.

---

## Global Constraints

- Another module only through its `api` package (`docs/team-rules.md` §2). `ObjectProvider` only for `BookingReviewReadApi`, because the review module only runs with the `reviews` profile.
- `checkReviewEligibility` is called with no transaction open: it can take 5 s.
- The six files from #99 stay letter for letter the same: `BookingReviewKey`, `BookingReviewLookupDto`, `BookingReviewQuery`, `BookingReviewReadApi`, `ReviewReadErrorCode`, `ReviewReadException`.
- No customer id, booking number or message text from Team 11 in our log.
- Errors are `ApiException(status, CODE, message)`; no own exception handler.

## Review Focus

1. More than 100 started stays → asked in groups of at most 100, every booking gets its own answer. (Task 1)
2. A provider id that isn't a UUID → no review and no error, because one odd row must not break the whole page. (Task 1)
3. The hotel is already in the next day while UTC isn't → the stay counts as started. (Tasks 1 and 3)
4. A `bookingRef` with `\u0000` typed by a customer → `404`, not a database error. (Task 2)
5. An answer with a missing field, or without a real `true` or `false` in `eligible` → an error, never "allowed". (Tasks 2 and 5)

---

## Task 1: My Bookings asks Review

**Files:** create the six files in `review/api/` (from `origin/feature/36-minh-reviews`), `bookingpayment/service/ReviewedBookings.java`, test `ReviewedBookingsTest.java`; change `BookingReadService.java`, `BookingSummary.java` (comment), `BookingReadServiceTest.java`, `BookingReadFlowTest.java`.

**Produces:** `ReviewedBookings(ObjectProvider<BookingReviewReadApi> reviews, Clock clock)` with `Map<String, UUID> reviewIds(UUID customerId, List<BookingRow> rows)`: booking number → review id, only for reviewed bookings.

- [x] Copy the six files; `git diff origin/feature/36-minh-reviews -- <the six paths>` is empty.
- [x] `ReviewedBookingsTest`, seen failing first: `onlyStartedStaysWithABookingNumberAreAsked` · `theHotelsDateDecidesWhetherAStayStarted` · `moreThanAHundredAreAskedInGroups` (201 rows → 100, 100, 1) · `aProviderIdThatIsNoUuidIsNotAsked` · `nothingToAskMeansNoCall` · `withoutAReviewModuleNothingIsReviewed` · `unreadableReviewsAre503` (`REVIEW_READ_UNAVAILABLE`).
- [x] Build `ReviewedBookings`; the tests pass.
- [x] `BookingReadServiceTest`, seen failing first: `aReviewedPastStayMovesToPast` (has its `reviewId`, not in Not Reviewed) · `aReviewedStayInProgressIsOnlyPendingAndActive` · `oneOrderShowsItsReview` · `anOrderBeforeCheckInNeverAsksReview` · `anOrderThatWaitsForTheProviderNeverAsksReview` · `aStayThatWasReviewedAndThenCancelledKeepsItsReview`.
- [x] `BookingReadService` asks once per request and passes `reviewed` to `BookingGroups.of`; the tests pass.
- [x] `BookingReadFlowTest` with a test bean that says B9 is reviewed: B9 in `past` with its id; B8 and B10 in `notReviewed`.

## Task 2: Ask Team 11 over Kafka

**Files:** create `bookingpayment/api/ReviewEligibility.java`; change `BookingPaymentApi.java`, `BookingPaymentService.java`, `PartnerClient.java`, `KafkaPartnerClient.java`, `PartnerCalls.java`, `SavedRequests.java`; tests `KafkaPartnerClientTest.java`, `SavedRequestsTest.java`, new `BookingPaymentServiceTest.java`.

**Produces:**
- `ReviewEligibility BookingPaymentApi.checkReviewEligibility(UUID customerId, String bookingRef)`
- `record ReviewEligibility(String bookingRef, UUID customerId, UUID providerId, Boolean eligible, LocalDate eligibleFrom, String timeZone, String reason, Instant checkedAt)`, the same fields as `Decision` in #99; `PartnerClient` has its own record with these fields
- `PartnerClient.Eligibility PartnerClient.reviewEligibility(UUID customerId, String bookingRef)`
- `PartnerCalls.ask(operation, aggregateType, key, data)`; the version without a key keeps using the request's own id

- [x] `KafkaPartnerClientTest`, seen failing first: `theReviewQuestionIsKeyedByItsBooking` (operation `booking.eligibility.get`, both fields, key = `bookingRef`) · `aNoKeepsItsReason` (`STAY_NOT_STARTED`) · `anAnswerWithoutEligibleIsUnavailable` · `anUnknownBookingIs404`.
- [x] Build the key, the operation and the records; the tests pass, and `KafkaLinkTest` and `SavedRequestsTest` still do.
- [x] `BookingPaymentServiceTest`, seen failing first: `theAnswerIsPassedOnUnchanged` · `aBookingNumberThatCannotExistIs404WithoutAsking` (null, blank, 65 characters, `"a\u0000b"`).
- [x] Build the method; the tests pass.

## Task 3: The stub answers too

**Files:** create `shared/partner/SavedBookings.java`, `bookingpayment/repository/SavedBookingsRepository.java`; change `StubPartnerClient.java`; tests `StubPartnerClientTest.java`, `StubBookingTest.java`.

**Produces:** `interface SavedBookings { Optional<SavedBooking> byRef(String bookingRef); record SavedBooking(String bookingRef, UUID customerId, UUID providerId, String status, LocalDate checkIn, String timeZone) {} }`. Only the stub uses it.

- [x] `StubPartnerClientTest`, seen failing first: `aBookingThatMayNotBeReviewedSaysWhy` (every reason in §3, in that order), `aStartedStayMayBeReviewed`, `theHotelsMidnightOpensTheReview`, `aBookingNobodyMadeCannotBeReviewed`.
- [x] `StubBookingTest.theSeededBookingsCanBeAskedAbout` on the seed: B8 (past, confirmed), B7 (still to come), B11 (cancelled), B6 (not confirmed), B13 (another customer's), unknown.
- [x] Build both; the tests pass.

## Task 4: Documents, full run, review

- [x] `33-payment-port.md` §2, §3 and §6 (the method exists), `backend/README.md` (stub), `PartnerClient` comment. In PR #116: `503 REVIEW_READ_UNAVAILABLE` for 7f and 7j, in Internal and Endpoints.
- [x] Full backend run, all tests (726 pass); then a review of the whole branch by a fresh reader, and fixes with a failing test first.
- [x] Real run with the `dev` profile (25 Dec): `GET /bookings/me` on the seed is the same as before, and a stay booked for today goes from "waiting" to Pending & Active and Not Reviewed. "May review?" has no address of its own until #125, so it is proven by the Kafka test, not by a call.
- [x] Learning guide and to-do lines in `docs/learning/` (not committed).

## Task 5: Minh's review and #99 (27 Dec)

- [x] Take in #152 and #99; one `Eligibility`, the abstract method in `BookingPaymentApi`, the `BookingPaymentService` of #99. Which booking numbers are asked at all is now tested by `ReviewEligibilityFacadeTest` of #99, so that case left `BookingPaymentServiceTest`.
- [x] `KafkaPartnerClientTest.anAnswerWithoutTrueOrFalseIsUnavailable`, seen failing first for `"true"`, `"false"`, `1` and `0`; then `AnswerCheck.eligibility` made strict.
- [x] `anAnswerWithoutOneOfItsFieldsIsUnavailable` and `anAnswerWithANumberForATextIsUnavailable`, one case per field, seen failing first; then `AnswerCheck.eligibility` checks every field.
- [x] `ReviewFlowTest` with real review databases: `aStayLeavesNotReviewedWithItsReviewAndComesBackWhenThatIsArchived` (one booking on each database) · `withoutKafkaAStartedStayCanBeReviewedAndAFutureOneCannot` · `anUnusablePartnerAnswerIsReviewEligibilityUnavailable`.

**Still open (in the team notes):** `BookingReviewReadApi` becomes required instead of optional once reviews run in every profile; Docker evidence for this card, with a review written from My Bookings.
