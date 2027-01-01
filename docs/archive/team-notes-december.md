# Team notes of December 2026 (archive)

_The team notes as they were on 1 Jan 2027, before they were shortened. Nothing was changed except the links. What is still open is in
[`team-notes.md`](../team-notes.md); boxes that are empty here are no longer kept up to date._

---

Things to **do** that don't fit a single card: follow-ups from reviews and meetings, and who is waiting on whom.
The rules and decisions that stay true are in **`docs/team-rules.md`**; this file only holds what still has to happen.
Reorganised on 16 Dec 2026: the old dated notes were sorted into the rules file, the lists below and **Done**.

**How to use this file**
- **Start at "Who does what now".** Each line says who, what, and the section with the details.
- Add a new item under its topic, and add a line for the person in the table. Each item says **who**, **what** and **why**
  (card, PR or doc). If it needs real work, also make a card on the board.
- When you've done your part, tick it `[x]`. When a whole topic is finished, move it to **Done** with the date.
- A new rule or decision goes into `docs/team-rules.md`, not here.

**Last updated:** 1 Jan 2027

---

## Who does what now

| Who | What | Details |
|---|---|---|
| **Ngọc Tài** | Team 11 answered (21 Dec), recorded with our replies (22 Dec). Replies file sent to Team 11 (24 Dec); agreements note, answers to their payment document and test-booking list (B2) sent on 27 Dec. **Their Catalogue side answered on 28 Dec** (room list, ratings, no REST, Tailscale); their Booking side agreed to no REST on 30 Dec and still has to answer three points, their Catalogue side one new point (1 Jan). Contract lock 2 is final since 1 Jan | [Team 11](#team-11-and-kafka) |
| | **All documents checked against the code (28 Dec):** what it found is in [its own part](#full-check-of-the-documents-28-dec). The plans moved to `docs/plans/`: [what is left](#plans-moved-to-docsplans-28-dec). The contract is copied to SharedDocumentation (29 Dec, and again on 30 Dec). **1 Jan: the final version is in both repositories** (`3c3851a3` here, `40f9a56` in SharedDocumentation). Copy it again after every later change | [Contracts](#api-contract-lock) |
| | **Release done (28 Dec, [PR #186](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/186)):** `main` has everything that was on `dev` that morning. The next one is at the end of Sprint 4; ask a teammate to open it | [Sprint housekeeping](#sprint-housekeeping) |
| | Minutes: Sprint 3 review + retro written (internal meeting #9, 22 Dec). The second stand-up of 21 – 27 Dec is internal meeting #10. Still missing: the Sprint 2 and Sprint 4 reviews (card #13), and two stand-up records for 28 Dec – 3 Jan (card #2) | [Sprint housekeeping](#sprint-housekeeping) |
| | **We speed up (decided 27 Dec),** to have more time for the lab test on **Fri 8 Jan**. The Sprint 5 plan is done (agreed 29 Dec). Own work is finished by **Mon 4 Jan**, code freeze **Wed 6 Jan** | [Sprint housekeeping](#sprint-housekeeping) |
| | **Tailscale:** installed on the machine for the joint test (29 Dec). Still to do: join Team 11's network, and try their broker from our backend container before the joint test | [Team 11](#team-11-and-kafka) |
| | Diagrams for Milestone 2 are in `docs/diagram/m2_diagram/` (27 Dec); their write-ups were corrected on 28 Dec. Still to do: the labels and four names **on the sheets**, before the final submission | [Diagrams](#diagram-updates-tài) |
| | Local clean-up: remove the work folders `RSCP-33`, `-34`, `-35`, `-39`, `-43`, `-44`, `-56`, `-72`, `-90`, `-91`, `-94`, `-95` (merged); `-104`, `-105`, `-107`, `-108`, `-109` (merged or done); `-37`, `-70`, `-75`, `-96`, `-97`, `-120`, `-127`, `-171`, `-cities` (their PRs are merged too); delete merged branches after the sprint | [Sprint housekeeping](#sprint-housekeeping) |
| | **Lead checks:** seven PRs were merged on 26 Dec; #142, #70, #166, #165, #160, #167, #168, #99, #156, #155, #175, #173, #174, #177, #178, #179, #180 and #172 on 27 Dec, #159, #181, #182, #184, #187, #188, #189, #101, #193, #66, #176, #100, #191, #183, #190, #198, #194, #196, #200, #199, #202 and #201 on 28 Dec, #211, #212 and #213 on 29 Dec, #215, #214 and #216 on 30 Dec, #152, #154, #171, #185, #217, #221, #219, #220, #223, #218 and #195 on 1 Jan. **Open: Edward's #192** (one point to fix), **#197** (Minh's point, needs `dev`) and **Nhật Anh's #222** (Tài reads it) | [After the merges of 26 Dec](#after-the-merges-of-26-dec) |
| | #79 parts 1 and 2 (PRs #114, #150) and the Kafka setup (PR #141) are merged (26 Dec). **Merged on 27 Dec:** #111, #116, #163, #149, #151, #169 and #170. **#176 and #66 are merged (28 Dec).** Minh confirmed the last fixes in #152 and #154 (28 Dec, evening) and found one new point, an empty transfer number in a payout message. Minh confirmed the fix the same evening and found one more, a zero character in a message, fixed on 29 Dec. Minh confirmed that too (29 Dec, morning) and found one new point in each PR; both are fixed. On 30 Dec Minh found two more small points in #152 and one in #154, fixed the same day. Minh confirmed them and found one new point in each PR, fixed the same evening. Minh confirmed those too and found one more rare case in each PR, fixed on 31 Dec. **Minh approved #152 and #154 on 31 Dec, both are merged (1 Jan).** Next: the small catalogue PR ([checks of 1 Jan](#checks-of-1-jan)) | [After the merges of 26 Dec](#after-the-merges-of-26-dec) |
| | **Tidy up the long documents, one at a time (from 1 Jan):** the list and the order are in [its own part](#documents-to-tidy-up-1-jan) | [Code notes](#code-notes) |
| | Dictionary: decide whether an unpaid Premium purchase may have `starts_at` without `ends_at` (PR #103 review) | [Code notes](#code-notes) |
| **Kiếm Minh** | Approved #70 (lock 1) and #142. [Kafka freeze #66](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/66#pullrequestreview-6526341489) rechecked and approved 28 Dec. The rating keys and retry states now match the contract. Joint testing remains on #139; the checklist is merged (#189). | [Team 11](#team-11-and-kafka), [Contracts](#api-contract-lock) |
| | #38 plan merged (PR #98, 24 Dec). With Tài: joint test with Team 11 (card #139), planned for Thu 31 Dec; no result is on the card yet, so agree the new day. The seed data for it is loaded (Tue 29 Dec, 10:59) | [Team 11](#team-11-and-kafka) |
| | #97 and #153 merged. Docker evidence is on #83. Follow up on Edward’s two non-blocking points below. | [Code notes](#code-notes) |
| | #110 (25 Dec) and #111 (27 Dec) are approved and merged | [Code notes](#code-notes) |
| | **Rechecked 28 Dec.** #176 and #66 approved and merged; #190 and #198 merged. The manual return fix passed. All six open PRs were checked again in the evening: #152, #154, #171, #185, #195 and #197. Checked once more on 30 Dec. **31 Dec:** Minh approved #152, #154 and the updated #171. Those three and #185 are merged (1 Jan). Minh approved #195 (merged 1 Jan) and has one point left on #197. Minh approved #215 and #216 (30 Dec, both merged). New in Sprint 5: #203 (backend check) and #205 (UX check 2); their first parts are merged (29 Dec, #212 and #213), and so is the Google sign-in evidence (#211). See the [review links](M2-contribution-tracker-december.md). | [After the merges of 26 Dec](#after-the-merges-of-26-dec) |
| | The five small points from the PR #91 review are checked (29 Dec, PR #212). Still to do: the small points from #153 and #157 | [Code notes](#code-notes), [Open design PRs](#open-design-prs) |
| | #29 Docker check posted. **Google sign-in #100 is merged** (28 Dec). [Local Docker check of the redirect and simulated cancellation](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/128#issuecomment-8143571570). [Real Google sign-up and returning sign-ins](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/128#issuecomment-8156962837) passed in local Docker on 28 Dec. See the [Google setup guide](../setup/google-sign-in.md). **WebSocket #101 is merged** (28 Dec); Nhật Anh's three follow-ups are merged too (#190). [#129 Docker evidence](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/129#issuecomment-8142677033) covers sign-in and socket closure on `dev` with `compose.full.yml`. The browser check was repeated on `dev` on 1 Jan, with everything merged ([#129](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/129#issuecomment-8278508466)), so **#129 is Done**. #159 is merged: the page is with Edward; an HTTPS setup needs its own `CP_ACTIVATION_KEY`. | [Seed and dev user](#seed-and-dev-user) |
| **Edward** | #165, #166, #174 (#145), #178 (#133), #179 (#124) and #172 (#79) are merged (27 Dec), #184 (#145) on 28 Dec. The fake Provider Portal is complete (#181 and #182, 28 Dec). #118, #119 and #124 are Done (28 Dec). **#133 is Done** (28 Dec): #183 is merged and its Docker evidence is there. **#191 is merged** (28 Dec): the right message after a phone login without a country code. **#194 (#134, admin page), #196, #200, #201 and #202 (both #145) are merged** (28 Dec). **#214 is merged** (30 Dec) with the small points of #194 and #202, so **#134 and #145 are Done**. **#220 (ratings in the fake Provider Portal) and #221 (payment page) are merged** (1 Jan), and #217 is reviewed. **Next:** #197 with `dev` merged in, Tài's one point on #192, the 11 findings of #204, and #135 ([below](#after-the-merges-of-26-dec)) | [After the merges of 26 Dec](#after-the-merges-of-26-dec) |
| | The resend button (#195) is merged (1 Jan). In review: profile follow-ups (#197) | [After the merges of 26 Dec](#after-the-merges-of-26-dec) |
| **Nhật Anh** | All Sprint 3 cards are Done. #138 (review test data) and #137 have their Docker results on the cards. **#215 (stub cursor, old notes) and #216 (Minh's UX findings) are merged** (30 Dec). **Minh's points of 30 Dec on #171 and #185 (#130) are fixed,** and Minh approved both. **Both are merged (1 Jan), and so is #223** (City field). **#130 and #137 are Done** (1 Jan). **Next:** #204 (UX check 1, PR #222) | [Seed and dev user](#seed-and-dev-user) |
| **Everyone** | The module rules are checked by a test since #142 (27 Dec): a wrong import between modules fails the build | [Code notes](#code-notes) |
| | Read `docs/team-rules.md` once; keep your own cells in `docs/M2-progress-tracker.md` up to date when your card moves | [rules](../team-rules.md) |

---

## Team 11 and Kafka

**Why:** Team 11 told us in chat (13 – 15 Dec) that there is **no shared broker during development**: each team runs its own
Kafka in Docker, and we connect to theirs only at the demo. So the broker date (Fri 18) and the Mon 21 connection test are
off. Sprint 3 is not affected (it uses the PP stub); the Kafka link from 22 Dec is built on a local broker with the fake PP.
**Everything we agreed with Team 11 is in `docs/team11-agreements.md`** (26 Dec); part 11 lists what they answered. **Everything we still have to remind them of is in one list,
[part 10 of `team11-agreements.md`](../team11-agreements.md#10-still-open)** (30 Dec): questions, what they send us, what they check before the joint test, and new contract rules. New reminders go there too, not here. The old
questions file and our replies are in `docs/archive/team11/`. The question numbers below (A1, B2, F1 …) are from those two files.

- [x] **Tài:** questions file and a short chat message sent (16 Dec), answers asked by **Mon 21 Dec**.
- [x] **Team 11 answered** (21 Dec, file returned with answers; their chat of 22 Dec: four amenities, USD). Recorded in
  the questions file with our replies of 22 Dec. **Decided by Tài, 22 Dec:** room prices in **USD**
  (cents) with Team 11's UUID room and package ids; amenities are **four** (`FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`,
  `PETS_ALLOWED`); we create `cp.events`; we accept a late `event.notification`; resent reads are re-run, not saved; we
  send our test bookings (B2); yes to ratings for several providers at once (E1, up to 50).
- **Decided by Tài, 22 Dec: Kafka (Ultimo) for every call between CP and PP, both directions** (Team 11's contract v2.1
  already works this way; their Catalogue has no REST for us). No partner REST and no `X-Service-Auth`. Team 11
  confirmed it: their Catalogue side on 28 Dec (no header, no REST fallback for ratings), their Booking side on 30 Dec (booking
  outcomes and payouts only over Kafka).
- [x] **Tài (contract lock 2, done in #116 and #163):** remove the partner REST rows from the External contract and the Endpoints file (search,
  rooms, cities, quotes, bookings, cancel, review eligibility, `POST /booking-outcomes`, rating stats) and the
  `X-Service-Auth` rule; Kafka becomes the only transport. Check #110 and #114 (partner stub only, no REST client yet).
- [ ] **Follow-ups from the answers (Sprint 4 planning, 23 Dec). All done on 1 Jan except B2 and F1:**
  - **Done. USD and new ids (Tài, with each owner):** partner stub prices and ids (#72), seed (#30, Nhật Anh), agreement G4 / G5
    (no VND rounding), my #114 tests (AUD today), frontend mocks and price display (#89 Nhật Anh, #86 Edward).
  - **Done. Four amenities:** stub, seed, search filters (#80, #89, Nhật Anh) and the contract.
  - **Done. Contract lock 2 (Tài):** C5 (room `nextCursor`, always `null` for now), C6 (drop `retryable`, `recoveryCpOrderId`),
    C7 (`quantityAvailable` in the quote; rename in `PartnerClient.Quote`), A10 (5 s first wait), A13, A14 (C8 goes
    with the REST rows).
  - **Done. Kafka (#37 Tài, #38 Minh):** image `confluentinc/cp-kafka:8.3.3` (KRaft), `SASL/SCRAM-SHA-512`, today
    `SASL_PLAINTEXT`, later `SASL_SSL` with their CA certificate (keep both in configuration); consumer group `sea-cp`
    (or `sea-cp.*`); test topic `test.cp-pp`.
  - **Done (PR #155). E1 (Minh, review module):** `rating.stats.get` with `providerIds` (up to 50) and `scope: ["OVERALL"]`.
  - **B2 (Tài):** the booking list is in `docs/team11-test-bookings.md` (42 bookings, dates counted from
    Tue 29 Dec, sent on 27 Dec). Our seed counts its dates from the day it is loaded (UTC), so for the joint test load our
    database fresh on 29 Dec, between 07:00 on 29 Dec and 07:00 on 30 Dec Vietnam time, or our dates won't match
    Team 11's. If the joint test needs another load day, give the seed a fixed date first. Then map their `bookingRef` /
    `quoteId` back into our seed. **Loaded by Tài on Tue 29 Dec, 10:59, on Tài's machine** (Docker project `rscp-joint`): all 42 bookings match the list.
    The data stays there until the joint test, so never run `down -v` on that project. Still missing: Team 11's table with their `bookingRef` and `quoteId`. The time for loading again is over (Wed 30 Dec,
    07:00), so their numbers now need a small script. Without them, cancelling and reviewing the test bookings can't be tested with Team 11.
  - **Asked in the replies file:** F2 (an empty room list) and F3 (ratings of several providers) are answered: yes (28 Dec). F1, the four extra
    quote fields (`providerName`, `roomName`, `roomType`, `images`), is still with their Booking side.
  - **F1 matters for the joint test (found 26 Dec):** #114 refuses a quote without the provider and room names, so if Team 11
    doesn't send them, every order fails. **Solved in PR #176 (merged 28 Dec):** CP then reads the names from Team 11's search and
    room list. We still ask for them, because it saves two or three messages for each order.
  - **What Team 11 still owes** (A1 – A4, D3): in [part 10 of `team11-agreements.md`](../team11-agreements.md#10-still-open).
- [x] **Tài, 28 Dec:** PR #66 has Team 11's answers. Most urgent from them now: access to their Tailscale network, the broker's address, our login, and when they are ready for the joint test (A4).
- [x] **Tài, 28 Dec (from the PR #98 review, 24 Dec): the older Kafka texts are in line with Team 11's answers:** `team-rules.md` §8, the hosting
  plan, the fake partner plan (§1.3, §7) and PR #66. What had to change:
  - **`team-rules.md` §8 (and the secrets rule in §2):** the login, the topic permissions and "no partner REST" are done in §8
    (26 Dec). Still to change: the shared broker is also used for the joint test, not only the
    demo; bookings, cancels, outcomes, payouts and events are all kept and retried every 60 s for up to an hour,
    not only events (a quote stops after the three resends, like a read); a late `event.notification` is accepted.
  - **PR #66 (`37-kafka-topics-freeze.md` §5 – §7):** PP uses two consumer groups (`sea-pp.catalogue`, `sea-pp.booking`), CP
    uses `sea-cp` or a name starting with `sea-cp.`; Team 11 creates six topics and CP only `cp.events`; a quote
    stops after the three resends (as §7 already says), but PP saves its reply; a resent catalogue or eligibility read is run again by PP, not replayed (CP still
    replays rating replies); no REST header.
- [x] **Team 11's answers in chat, 28 Dec** (their Catalogue side), all in `team11-agreements.md` and in our contract:
  - **Room list** for another city or provider type: an empty list, as we asked. `NOT_FOUND` when the provider doesn't exist **or has no room on sale**.
  - **Ratings of several providers:** yes to all three points (at most 50, key `correlationId`, all or nothing).
  - **No REST:** yes for their Catalogue service. Their Booking service followed on 30 Dec.
  - **Connection:** over Tailscale, not only the local network.
  - Our code already works this way, so nothing had to be built. Only the comment "F3 is still open" in `RatingListener.java` is old (Minh, with the next change there; done in #154, 29 Dec).
- [ ] **Team 11's Booking side still has to answer** (they are asking): the names in the quote (question 1), every field in a
  refused review check (question 5), and, new on 28 Dec, every field of the booking and payout messages (question 6). New on 1 Jan for their Catalogue side: a room without a price (question 7). Question 1 doesn't block us since #176 (merged 28 Dec).
  Their public code already sends every field for question 5, and for question 6 in the booking message and in the answer to a cancellation (1 Jan); the payout message isn't there yet. Question 6 matters most:
  if they leave out a field that is empty, we refuse the message and the booking stays "waiting". Without question 5, a customer who may not review sees an error instead of the reason.
- [ ] **Tài, before the joint test: Tailscale.** Installed on 29 Dec. Join Team 11's network, then check from inside our backend container that the broker's Tailscale address works and that the broker gives the same address back
  (rows 1 and 2 of §10 in `37-kafka-topics-freeze.md`). This can be done before their Booking service is ready.
- [x] **Tài (25 Dec): a quote request stops after three resends (1, 3 and 9 s).** Lock 2 had put quotes in the one-hour
  group by mistake: our question to Team 11 never listed them there. Corrected in #116 and the hosting plan. Team 11
  still saves its quote replies, so a resend gets the same quote.
- [ ] **Catalogue test with Team 11 (search, rooms, ratings): our side is ready on `dev`** (Tài, 28 Dec; the city list, PR #217, is in since 1 Jan). Rehearsed in Docker with a broker that has a login (SCRAM-SHA-512) and the
  permissions we agreed, and the fake Provider Portal: login, `cp.events` created, search, room list, and ratings for one and for 50 providers. A wrong password is refused.
  What we need from them for it is in [part 10 of `team11-agreements.md`](../team11-agreements.md#10-still-open), "For the connection test". It needs no open PR and none of the test bookings.
- [x] **City list, gap found 28 Dec, closed 1 Jan (PR #217):** the contract says that our cities are kept in step over Kafka (`catalogue.cities.list`), but nothing in the app sends that request. `GET /cities` reads our own four
  cities from a migration. Decide: build a small sync, or change the sentence in the Internal contract before Fri 1 Jan, 18:00.
  **30 Dec: Team 11 sent their list, 20 cities** (part 4 of `team11-agreements.md`). Our four IDs match. Only one name differs: theirs is "Viet Tri", ours "Viet Tri City". A provider in one of
  the other 16 cities can't be found in our portal yet. **Decided by Tài, 30 Dec:** both. A migration adds the 16 cities, so our pages have the whole list also when Team 11 is off. The backend also fetches their list once at every start (`CityListFetch`), as agreed with them: new cities, names and time zones are taken over, nothing is deleted. The code and the contract text are in [PR #217](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/217), which also collects what we find in the first catalogue test. Approved by Edward on 31 Dec, merged on 1 Jan.
  - Their list has no time zones, so we filled them in. The backend's log shows any difference at the first start with their broker (`docs/setup/139-api-test-list.md`, part 2a).
  - A city that they add while our backend runs shows up after our next restart. Accepted: their list only changes through a migration.
  - With 20 cities, a quote without names (question 1) costs more: `RoomNames` searches city by city in the quote's time zone, up to 10 in Vietnam instead of 2, and starts no new call after 5 s.
- [x] **Minh (PR #66):** [Rechecked 28 Dec](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/66#pullrequestreview-6526341489). The seven topics match the agreement. Broker checks are separate (#139).
- [x] **Minh (#38):** §8 of `docs/plans/infra/38-kafka-hosting-plan.md` filled with Team 11's answers (PR #98, merged 24 Dec).
  Card #38 is in Staging.
- [x] **Tài (#117, partner link), Done 1 Jan:** the Kafka setup (PR #141, 26 Dec), the questions to Team 11 (PR #149: cities, search, rooms and quote, saved requests,
  resends) and the paid booking (PR #151) are merged (27 Dec), so #126, #118 and #132 can build on them. #176, orders without names in the quote, is merged (28 Dec); that was the last code. The card is Done since 1 Jan ([Docker evidence](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/117#issuecomment-8278506383)).
  Cancelling moved to #120 (Done too). **Still open, now with #139:** before the joint test, try Team 11's login,
  and mount their certificate in Docker if they switch to TLS.
  - Done in #149 (26 Dec): only the Kafka client waits 5 s now, for search and for orders, and the quote uses the contract's name `quantityAvailable`.
  - **For #120 (Tài), all done:** (1) add the cancel command to the messages we keep resending (`SavedRequests.KEPT`); (2) booking outcomes,
    payouts and their notices; a refused booking shows `REJECTED` today, without a notice or the money back; (3) an outcome that
    comes before the answer to the booking must also close the booking command. All three are built, together
    with cancelling: PR #152, merged 1 Jan.
  - `PaymentSweepsTest` and `KafkaBookingTest` could fail now and then. Both are fixed since #152 (1 Jan): a branch that still has it takes the new `dev`.
  - **Done 27 Dec (PR #172, Edward).** ~~Nhật Anh (small, My Bookings, #89):~~ read `cancellationStatus` in `BookingCard`: show "Cancellation requested" and hide the
    button while it is `REQUESTED`, show "Cancellation refused" when it is `REJECTED`. Today the page forgets the request after a reload.
  - **For #132 (Edward), in PR #192:** add `event.favorited` to `SavedRequests.KEPT`, so it is resent for an hour like a booking.
  - **Two texts changed (Tài, done 28 Dec):** the booking message is stored only in `kafka_request`, not also in `core_outbox`: the Milestone 2
    data dictionary §11, and `37-kafka-topics-freeze.md` §7 point 4 (PR #66).
  - **After it merges, everyone:** orders paid with the older code keep showing "waiting for the provider". Reset the local database once.
  - **Known limit:** an answer that comes after the hour, while our database is down, is lost. The order is already marked `UNKNOWN`
    with an error in the log; the backend README shows how to send the message once more.
  - The run with the fake Provider Portal is done (1 Jan, the evidence above).
- [x] **Tài (#121, USD in the stub):** merged 26 Dec (PR #140, approved by Minh). Docker evidence for the card: a search and an order with USD prices. Tried with #150: every room of the stub can be ordered and paid.
- [x] **Edward (#118) and Nhật Anh (#122) (done 27 Dec, PR #180):** use the same room IDs and USD prices as the stub (#121). The sold-out room is ours
  alone, so its ID is our own choice: `b0000000-0000-4000-8000-000000000099`, 82.00 USD, one left. The fake PP plan
  (`39-fake-pp-responder-plan.md` §6, §8) still has the old names; its status line says that the fake uses Team 11's IDs.
- [ ] **Minh + Tài (#139):** the joint test itself. Nothing has been tested on the shared broker yet; the steps and the
  evidence to keep are in §6 of the hosting plan.
- [ ] **Team 11's payment document (26 Dec).** It fits what we built. Our answers to its six points (sent 27 Dec) are in part 5 of `docs/team11-agreements.md`; the file we sent is in the archive since 30 Dec.
  What it means for us:
  - **Tài (#150):** done 26 Dec (`c3f9f6f`), as contract 7i says: every payment of ours has `system=cp`; a booking also has `cpOrderId`
    (was `orderId`), `customerId` and `quoteId`. A Stripe message with `system=pp` is Team 11's: we answer 200 and change nothing. This
    also closes the blocker Minh found the same day; Minh and Edward approved it, and it is on `dev` (PR #150). #151, #152 and #154 get it when they take in `dev`.
  - **Tài, when Team 11 sends them:** their Stripe test key goes only into `infra/.env`; finish the setup of the returns account
    through their link, and tell them when it can receive transfers.
  - **Joint test (#139):** pay with `4000 0000 0000 0077`, because only then is the money available for the return at once. Their document
    has ten test cases; use them next to §6 of the hosting plan. First check that one payment and its return both show USD.
  - Already built: a payout tried again after `FAILED` (#152), the PaymentIntent as `paymentRef` and USD only (#150).
  - **What the full payment test still needs (27 Dec):**
    - From Team 11: the connection and the Stripe items in [part 10 of `team11-agreements.md`](../team11-agreements.md#10-still-open).
    - From us: all the code is on `dev` since 1 Jan (#152 was the last). Only `STRIPE_WEBHOOK_SECRET` in `infra/.env` is missing (Tài; a new one
      when Team 11's key arrives).
    - The Stripe part (pay, a declined card, ignoring their events, one payment and return in USD) can be tested as soon as their key and link are here.
    - The names in the quote don't block it any more: without them CP reads them from Team 11's search and room list (PR #176, merged 28 Dec).
- [x] **Tài, done 27 Dec:** Team 11 has the agreements note, the payment replies and the booking list.
- [x] **Tài, 30 Dec:** the six payment points are in part 5 of `docs/team11-agreements.md`, and the payment replies are in `docs/archive/team11/`.
- [ ] **Tài, more files for the archive later:** `team11-test-bookings.md` after the joint test; `docs/diagram/m1_diagram/` after #192 merges
  (many documents link to it); `79-pr2-stripe-plan.md` and `117-pr3-booking-command-plan.md` after the code freeze (the README and a code comment link to them).
- [x] **Tài, 28 Dec (PR #66):** `37-kafka-topics-freeze.md` links the agreements note, no longer the old questions file.

## API contract lock

**Why:** the M2 API contract goes into the squad repo by **Fri 1 Jan, 18:00** (Sprint 4 row "M2 API contract final"), and
anything written for Team 11 uses plain words. **Lock 1** is PR #70: consistency fixes, the internal decision codes
(29 places in the External contract) replaced by the rule in words, open items marked, and the Agreement's "Updated"
line extended (13 Dec paging, the open list).

- [x] **Contract clean-up: PR #163 (Tài, 26 Dec), on top of #116. Both merged 27 Dec.** One overview page (`README.md`), the shared rules written once, shorter
  External and Internal; the Endpoints file and four old notes move to `docs/archive/api-contract/`. No rule changes. **Merge order: #70
  (merged 27 Dec) → #116 → #163, before Fri 1 Jan, 18:00.** Minh reviews. **27 Dec (`70d2caa`):** it points at
  `dev`, contains the new #116, and the old paths of the account addendum are updated. Minh approved both.
- [x] **Tài, ask Team 11 (asked on 27 Dec, question 5):** do they send every field of the review check (`providerId`, `eligibleFrom`, `timeZone`, `checkedAt`) also when the
  answer is "not eligible"? #99 answers `502` when one is missing. In External's open list (#163) and, since 27 Dec, as point 5 in part 10 of `docs/team11-agreements.md` (sent 27 Dec, no answer yet).
- [x] **Contract follow-up, 26 Dec (all merged; checked again 28 Dec):** Minh approved #70 (merged 27 Dec) and reviewed #116 and #163. **The three new points on #116 are in
  (27 Dec, `0da4884`; waits for Minh):** what CP does
  when the answer to the review check is incomplete; the Premium answer in #34; and that Payment's Stripe session and Premium's `checkout_opened_at` are two
  separate records (#33 §4.5). Also added: the error codes the reviews backend (#99) really sends. #163 has the same changes (27 Dec).
  Before the freeze, align incomplete evidence with `REVIEW_ELIGIBILITY_UNAVAILABLE` and update the Premium response in #34 to match Internal §5a. See [#116](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/116#pullrequestreview-6515748122).
  - **#70 (Premium, §4.5 of #33, §4.2 of #34, 5a in Internal and Endpoints):** say what happens when the **first** try to open Stripe failed and the
    customer tries again. Tried by Minh on #150: the same key within 3 minutes can still get a page; the same key after 3 minutes ends
    the purchase at once (`checkout_not_opened`) and a new one can start; **another** key waits 35 minutes; a purchase with a recorded
    page stays protected. #33 said that only the 35 minutes or Stripe can end a purchase. Decided by Tài: the code stays, the texts now say it.
  - **#116 and #163 (429 on `POST /auth/refresh`):** the page never repeats it by itself (`session.js`): it keeps the session, and the
    customer tries again after `Retry-After`. Both now say so. Described
    separately: the one automatic repeat after `CSRF_INVALID`, which never applies to the one-use Google ticket.
  - **#116:** the fields of a refused review check and the rating batch (F3) are marked as open until Team 11 confirms them.
  - **#163, solved 27 Dec:** the conflict in `docs/plans/security/40-security-plan.md` near line 231 keeps both links, to `../team-rules.md`
    **and** to `../archive/api-contract/Account-Profile-Addendum-Proposed.md`.
- [x] **Tài (done in #70; the Premium wording again on 26 Dec):** answer Minh's four PR #70 points from 16 Dec (his 19 Dec recheck confirmed only the Kafka wording): (1) Premium
  checkout wording to match #112 (blocked until Stripe confirms unpaid; 35 minutes only without an opened page); (2) a
  distinct cancellation-refused notice keyed by the cancel command, and how the latest CANCEL maps to
  `cancellationStatus` (seed B11 vs B12); (3) mark C5 (room `nextCursor`) and C8 (REST outcome errors) as proposals;
  (4) the event example is a day late: 11 Feb 00:00 in Vietnam is `2027-02-10T17:00:00Z` (and the related Kafka and
  notification examples). Then Minh approves.
- [x] **Tài, done 29 Dec (`cdfaca2` in SharedDocumentation; again after #152):** copy `README.md`, `Team12_API_Shared_Rules.md`, `Team12_API_Contract_External.md`, `…_Internal.md` and
  `CP-PP-Agreement.md` into `SharedDocumentation/API Contract/Team12/`, and take the old Endpoints copy and agreement notes out there.
- [x] **Full checklist for lock 1 and lock 2 (recheck of 22 Dec), finished and removed 1 Jan (Tài):** the last two code points
  (`cancellationStatus` on a booking notice, and the "cancellation refused" notice) came with #152. One point is left and is now in
  "Ask Team 11 for their current contract" below: compare it with ours. The old file is in the Git history: `git show 42e3a0db:docs/api-contract/contract-lock-checklist.md`.
- [ ] **Lock 2 (Tài + Minh): final since 1 Jan, 17:15** (`3c3851a3` on `dev`, `40f9a56` in SharedDocumentation; Minh [compared the two copies](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/131#issuecomment-8278614887) of the version before). Nothing new goes in now except a Team 11
  answer. The open points are in [one table of the External contract](../api-contract/Team12_API_Contract_External.md#open-points). After each answer: change both repositories and write both commits on card #131.

## Open design PRs

- [x] **Nhật Anh (from the PR #94 review), done 28 Dec in PR #187:** (1) after signing in from a provider page the title says
  "Accommodation provider": carry the name through the login (§7 Q3); (2) _done:_ **Write review** passes the booking; (3) "The reviews have changed"
  stays visible after All reviews is closed and reopened: reset `hasChanged` on close (Edward's PR #94 review).
- [x] **Card #89 (Done, 27 Dec):** Deployment moves to Sprint 4, after #80 (Docker runs without mocks; search, rooms and
  booking need #79 and #80).
- [x] **Minh (Sprint 4, from the PR #95 review; done 26 Dec, PR #157, `nginx:1.30-alpine` with its digest):** pin the nginx image (`nginx:stable-alpine` floats; `resolve` in
  `nginx.conf` needs ≥ 1.27.3). Edward suggests `nginx:1.30-alpine`.
- [x] **Everyone with a card in Staging (every Sprint 3 card except #87 is Done, 28 Dec):** #81 is merged, so Docker evidence can be added now, following the 20 Dec rule
  in `docs/team-rules.md` (stack healthy, the card's migrations applied, what works without signing in). Owners were
  asked on the cards on 22 Dec: #29 (Minh), #73, #86, #87 (Edward), #74 (Nhật Anh); #44 and #45 are design cards
  ("Deployment check not applicable" if docs only). #72, #75, #77 are Tài's.

## Seed and dev user

- [x] **Nhật Anh (#30, done):** update the PR #107 description, the card's evidence: it still lists `R__seed_1_reference.sql`,
  says other profiles get empty tables and quotes 138 tests (asked in Tài's approval, 21 Dec).
- [x] **Minh, after #107:** #96 and #97 merged. Drafts #99, #100 and #101 use the same `CpBackendApplicationTests` as `dev`, including the country migration and default-profile checks.
- [x] **Minh (#71, #82):** PR #96 merged 23 Dec. `IdentityQueries` provides `AccountApi.emailOf` for #88 in every profile. `SeededCustomerLookup` implements only `DevCustomerLookup`.
- [x] **Minh (#82):** [Session evidence](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/82#issuecomment-7998383699) posted 23 Dec and [profile evidence](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/83#issuecomment-8068349793) posted 25 Dec. Both used a test activation digest. Neither run tested email delivery.
- [x] **Minh (#128, PR #100)** verified [real Google registration, returning sign-ins and logout](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/128#issuecomment-8156962837) in local Docker on 28 Dec (`032e02b1`). All three session families were revoked after logout. Deployed HTTPS was outside this run. The local callback is
  `http://localhost:5173/api/auth/sso/google/callback`. With only `openid email profile`, no list of test users is needed ([Google's help page](https://support.google.com/cloud/answer/15549945)). The keys go into `infra/.env` only and are sent privately.
- [ ] **Minh and Edward (#128)** still need to confirm the joint browser check. The evidence above covers Minh’s run.
- [x] **Tài (#79, Sprint 4 partner link), built in #149:** the resend job reads only `kafka_request`, never the order or command status;
  the seed leaves B2 – B4 unfinished on purpose (#32 plan, PR #107).
- [ ] **Everyone, before the demo and each `dev` run used as evidence:** `docker compose down -v`, then start
  again. Seed dates are set at loading time, and changing a seed file doesn't update rows that are already there.
- **In the demo, don't reload pages too often.** Each reload checks the session, at most 20 times a minute, and in Docker all browsers count as one address. After that the login page says
  "We couldn't check your existing session" and counts down for up to a minute (seen 28 Dec).
- [x] **Minh:** [#29 Docker evidence](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/29#issuecomment-7998391921) posted 23 Dec. The default stack rejects anonymous access. A separate local dev JAR verified the seeded A1 fixture.

## Code notes

### Checks of 1 Jan

- **Team 11's public code, compared with our contract** (Tài, 1 Jan, only read, their `dev`). It fits for the city list (20 IDs, names and time zones), the message format, the filter codes, the answer to the
  review check (all eight fields), the booking outcome (all nine) and the answer to a cancellation (on their `dev` since 1 Jan, 16:34). Not compared yet: the event suggestion in detail and their rating request.
- [ ] **Tài, with the next message to Team 11:** the new points are in [part 10 of `team11-agreements.md`](../team11-agreements.md#10-still-open): a room without a price, the end date of a discount, our username `sea-cp`, the topic
  `test.cp-pp`, and `KAFKA_PUBLIC_HOST`. The answer to their question about a booking that is already cancelled is there too; our code from #152 takes that answer as it is.
- [ ] **Ratings on Team 11's page, found by Minh on 1 Jan** ([#131](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/131#issuecomment-8278713972), checked in their code by Tài): their page sorts the feedback options by a field `starGroup`, which isn't in the contract, and hides every option without it.
  So their Service, Friendliness and Room tabs would show our averages but none of our options. It is in part 10 as a reminder. If they need the groups, we can add `starGroup` as a new optional field (both teams agree first). In the joint test, open the three tabs.
- [ ] **What a joint test can show now:** the connection, cities, search, room list, ratings, event suggestions and the review check. **Not a whole booking:** their quote and booking answers aren't connected yet, and paying
  money back isn't built (their document, 1 Jan).
- [ ] **Tài, small PR for the catalogue (#217 is merged):** a room without a price is skipped instead of the whole answer being refused (`AnswerCheck`), whatever Team 11 answers to question 7; and
  [Edward's three points on #217](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/217#pullrequestreview-6577441498): a changed city that the database refuses must not stop the whole list, a city that is in the list twice counts once, and one line
  that a changed time zone doesn't move reminders that are already planned.
- [ ] **Decide (Tài, Edward): the rating on the result cards.** Team 11 sends no `overallRating` in the search, because the ratings are ours. Against their system every card says that there are no ratings, although the details
  show them. Proposal: our backend fills the rating in from our own reviews.
- [x] **Edward, #195, the resend button, merged 1 Jan.** Tài pushed Minh's small test point first: the test waits for the request instead of 20 ms.
- [ ] **Edward, #197 (#171 is on `dev` since 1 Jan)** ([Minh](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/197#pullrequestreview-6581074906)): use `onClick={byHand(reload)}` from `shared/http/session` on **Reload profile**, keep the first automatic read as it is, and test the retry by hand.
- [ ] **Tài, #207: [Minh's five points](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/207#issuecomment-8251949461) on the design files:** how a payment is recovered without the webhook, how ratings are read and cached, names in two traces, details of events and
  live notices, and old labels, dates and the PNG export. All 32 tables and 268 columns match.
- [ ] **Edward, [first UX check of #204](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/204#issuecomment-8272255319) (Nhật Anh):** 12 findings, 11 for Edward. Most important: pressing Enter twice on **Cancel event** cancels the event for good. Number 11 is fixed in PR #223.
- [ ] **Minh (#205), [retest of 31 Dec](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/205#issuecomment-8251953108):** three dialogs still lose the keyboard focus (#135), and the last pass comes after #135 (#171 and #185 are in since 1 Jan).
- [x] **Tài (#131), 1 Jan, after #152, #154 and #217:** all five contract files copied to SharedDocumentation from the last version on `dev`, both commits are on the card ([Minh's check](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/131#issuecomment-8274576381)).
- [ ] **Tài (#131):** ask Team 11 for their current contract: the one in SharedDocumentation is still v2.1 of 3 Dec. **Then compare it with ours, line by line**
  (the last point of the contract lock; on 1 Jan only their public code was compared).
- [ ] **Tài (#13):** the real dates and the people present for the Sprint 2 follow-up and the Sprint 4 review. [Minh's input](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/13#issuecomment-8251956674) is on the card.

### Documents to tidy up, 1 Jan

Tài goes through these one at a time, in this order. Nothing is deleted: old text moves to `docs/archive/`. Words counted on 1 Jan.

- [ ] **1. This file** (22,000 words): 139 finished points stand between 55 open ones, and "After the merges of 26 Dec" alone has 6,900 words, mostly old reviews. Keep only what is open; the rest goes to the archive.
- [ ] **2. `docs/M2-contribution-tracker.md`** (8,200): table cells with up to 3,200 characters. They have to be short anyway for the contribution sheet (#209). Keep who, what and the dates; the review links go into a list below each table.
- [ ] **3. `docs/M2-progress-tracker.md`** (3,600): "Last updated" is one line of 2,500 characters, and part 6 repeats these notes. Cut both.
- [ ] **4. The joint test:** the same test is described in `docs/setup/139-joint-test.md`, `docs/setup/139-api-test-list.md`, part 6 of the hosting plan (#38) and part 10 of the topics page (#37). One sheet to follow on the day; the others link to it. With Minh.
- [ ] **5. Four design plans of mid-December** (17,500 together: #40 security, #41 Google sign-in, #42 live notices, #36 ratings): long paragraphs written as proposals, but everything in them is built. A short "how it works now" for each; the proposals go to the archive. With Minh.
- [ ] **6. How to run the project:** `README.md`, `backend/README.md`, `docs/setup/docker-guide.md` and `docs/setup/full-stack.md` explain partly the same. One start page that says which guide is for what.
- [ ] **7. Finished build plans** (`79-pr2`, `117-pr3`, `120`, `127`, and part 9 of the fake Provider Portal plan with 16 boxes that were never ticked): to the archive after the code freeze, because comments in the code name them.
- [ ] **8. `docs/api-contract/CP-PP-Agreement.md`** (4,600): table cells with up to 1,400 characters, and much of it is also in the External contract and `team11-agreements.md`. It is part of the final contract, so not before the submission.

**Long, but fine as they are** (reference, with a clear order): the Internal and External contracts, the data dictionary, the diagram write-ups, the seed plan and the page plans.

### After the merges of 26 Dec

- **#114 (orders and My Bookings), #140 (USD in the partner stub), #141 (Kafka setup) and #150 (Stripe payments) are merged.** No reset needed: #150 has one new migration,
  which runs by itself at the next start. Kafka is off by default, and the `dev` profile needs no Stripe key.
- **#153, #157, #164, #158, #146 and #147 are merged too (the same evening).** New theme, homepage, and a fixed nginx version.
  No new frontend packages; if you use Docker, rebuild once: `docker compose up -d --build` in `infra/`.
- **An approval can disappear seconds after it was given,** also when nothing changed. On 27 Dec (#155) the merge went through anyway; since 28 Dec (#181, #182) GitHub stops it and asks for the
  admin option. So look at the approval right before merging.
- **Rule for PRs built on another PR:** when the lower PR merges, GitHub drops the approvals of the ones above it ("The merge-base changed after
  approval"), even when nothing changed in them. So: merge the lower one, merge `dev` into the next one if needed, and only then ask for its approval.
  This happened to #140, #150 and #147 on 26 Dec, and will happen to #151, #152 and #154. A PR that moves to `dev` from another branch also has no check
  yet: push to it, or close and reopen it, and GitHub runs one.
- **When Tài may use the admin bypass (26 Dec):** only for a PR that its reviewers already approved, when GitHub dropped the approval and since then either
  nothing changed (#140, #147) or only something small did, like solving a small conflict while merging `dev` in (#150: `infra/.env.example`). The checks must be
  green, and a comment on the PR gives the reason. Not when the code itself changed after the approval, and not while a reviewer's point is open.
- [x] **Tài, #150:** merged 26 Dec (`176bad3`). `dev` was merged in first (`c3170ad`, 541 tests); `infra/.env.example` keeps the Kafka block and the Stripe block.
- [x] **Tài, #149 and #151:** `dev` and Minh's points of 25 Dec are in (26 Dec; `78b2ce7`, 613 backend tests, and `6dbeced`, 677). Minh checked #149 again on 26 Dec.
- [x] **Tài, #149, Minh's two new points (26 Dec, 17:00 UTC): done 27 Dec (`b55aa06`), 625 backend tests pass with `dev`. Merged 27 Dec.**
  1. An answer with the right request number but **without `ok`** is ignored like a stranger's message: the customer waits 5 s and gets 504, and the saved
     request stays open. It must count as an unusable answer: 502 at once, the request closed and not sent again. Messages that aren't ours are still ignored.
  2. Saving the request and sending it happen **before** the 5-second wait starts: with the table locked, a search still waited after 6.3 s. The whole
     wait (save, send, answer) gets one limit of 5 s; the saved resends stay. Tests: a blocked save, and a normal late answer.
- [x] **Tài, #151, Minh's recheck (26 Dec, 17:03 UTC), done 27 Dec (`f45a3bd`; 713 backend tests with `dev`, 0 failures). Merged 27 Dec:**
  - **Blocker:** a booking answer with `1.9` or `"1"` for the version or the rooms was read as 1 and booked. The numbers must be checked in the JSON itself;
    otherwise the order becomes `UNKNOWN` and no booking is saved. The fix is on the PR, together with the new #149.
  - **To document:** without Kafka, a stop between saving the payment and the stub's answer leaves the order waiting for good. The joint test and the demo use Kafka.
- [x] **Tài, #152, Minh's two payout cases (25 Dec), done 27 Dec (`2e9b80a`; 923 backend tests with `dev`, 0 failures). Waits for Minh:**
  - A payout that comes before its booking or refusal waits in `inbox_message` (`RECEIVED`) and counts only with the right booking number; a wrong one is set
    aside. Team 11 already got "recorded" for it, so a person must tell them; a corrected message needs a new `outcomeId`.
  - The new #151 is in: the resend job in two steps, `BookingConfirmation.inventory`, and the test with a bad first answer and then version 2.
  - A broken answer to a cancellation, also without `ok`, is "unclear" now; before, nobody was told. The README step to send a cancellation again was wrong and is tested now.
  - It no longer conflicts with `dev`. The new `dev` with Nhật Anh's fix from #111 is in too (27 Dec, `033ef3d`; 955 backend tests).
- [x] **Tài, #154:** Minh's points are in (27 Dec, `707bcd8`), and his last one too (`e240337`): a booking number with a line break or another control character
  is refused before we ask Team 11, with its test. The new #152 is in. Waits for Minh; it merges after #152.
  - `eligible` counts only as a JSON `true` or `false`; the text `"true"` and the number `1` are refused.
  - The new #152 and #99 (`81f5449`) are merged into it, with one `Eligibility` and one `reviewEligibility`. If #99 still changes, take it in again.
  - `ReviewFlowTest` checks My Bookings with two real review databases, before and after a review and after archiving it.
  - Without Kafka a review can be written with the stub's answer. The sentence in `docs/setup/reviews.md` changed; Minh confirmed it (27 Dec).
- [ ] **Everyone with a local database, before updating to #151:** look for paid orders that were never sent. The query and what to do with each one are in
  `docs/plans/backend/117-pr3-booking-command-plan.md` ("Before you update"). Never reset the database to get rid of a paid order.
- [x] **#142:** Nhật Anh kept both dependencies, Minh approved `7a73412` again after all seven module tests passed with `dev`. Merged 27 Dec (`cd5fc43`).
- [x] **Minh, #111:** checked and approved (27 Dec, `d2931a0`). The fix for the favourite race is pushed (27 Dec, `189266e`) with two tests, one for each order, and `dev` is merged in (601 backend tests). Edward hasn't answered and can still object on the PR.
  **Merged 27 Dec. Tài:** take it into #152 and #154. Both sides change `CP_FRONTEND_URL` in `infra/docker-compose.yml`: keep our own value for it, with
  `CP_BROWSER_ORIGIN` as the fallback (Minh). #159 (resend activation email) merges after #111 (answered on #159, 27 Dec).
- [x] **#155 (rating requests), merged 27 Dec:** Minh's fixes are in (`d6c7c62`), and Tài checked them: every point is solved; 805 backend tests pass with `dev`, and 1020 together with #152, #154 and #176. First review: [Tài's review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/155#pullrequestreview-6518851270) of 27 Dec. Together with `dev` all 587 backend tests pass, and it works with real messages in the full
  Docker stack. The review asked for two fixes: a field sent as `null` must count as left out, and a request with `"error": null` must get an answer. Smaller: log a dropped message,
  update `docs/setup/kafka-ratings.md`. It doesn't have to wait for Team 11's answer on ratings of several providers.
- [x] **Tài, after #155, done 27 Dec:** the rules for the message key and for `null` are in the contract (External, `rating.stats.get`), and two old remarks are out of
  `docs/setup/kafka-ratings.md`. For one provider the key must be its ID; for several, CP also answers with another key and logs a warning.
- [x] **PR #170 (Tài, small fix in the shared Kafka code), approved by Minh and merged 27 Dec:** a request from Team 11 with `"ok": null` was refused without an answer, also a booking outcome. Now `null` counts
  as left out. Answers stay strict: `PartnerCalls` (#149) refuses one without `ok`. 579 backend tests pass, and 287 Kafka tests together with #154 and #155.
- [x] **PR #176 (Tài), approved by Minh and merged 28 Dec: an order works when Team 11's quote has no names.** CP reads the provider name and room type from their search, and the room
  name and images from their room list (rules: `docs/plans/backend/79-orders-and-bookings.md` §4, step 5). No change to the contract, the database or the frontend.
  634 backend tests pass, and 1002 together with #151, #152, #154, #170 and `dev`. Not tested with Team 11's broker. #149 is in (27 Dec), so it can merge once Minh approves.
- [x] **Tài, small points from the reviews of 27 Dec:** the full-stack guide says "at least" instead of a fixed number of bookings (Minh; done after #173). Done after #175: the rows "notifications" (#88 ✓) and "review" (#126 ✓) in the progress tracker. Done with #152:
  `PAYOUT:{orderId}:{version}` in `dedupe_key` of `CP-data-dictionary.md` (Nhật Anh).
- [x] **Minh, a test that failed now and then (found 27 Dec, fixed the same day in #175):** `ReviewFlowTest.mineUsesOriginalCreationTimeAndBreaksTiesAcrossThePageBoundary` (on `dev` since #99)
  reads the review index right after each save. If the background job (`LocatorOutbox.relay`, every 500 ms in this test) holds that row at the same moment, the
  save skips it, and the test finds nothing (line 193, "No value present"). With the job at 1 ms, 13 of 25 repeats failed. Now the test waits
  for the index, and all 25 pass. **A check that fails only on this test:** take the new `dev` into your branch.
- [x] **PR #175 (Minh), approved by Tài and merged 27 Dec:** a booking number with a line break, a tab or another control character gets `400` on `bookingRef`, and
  Team 11 isn't asked. Tài changed one test, because it clashed with #154 (an old number is now stored directly in the table).
- [ ] **When Team 11 sends their booking numbers (Tài, Nhật Anh; card #139):** `bkg_seed_…` is in two seed files, `core/R__seed_4_bookings.sql` and
  `review-shard/R__seed_reviews.sql` (since #173). The data for the joint test was loaded on Tue 29 Dec, and a new load would shift the dates, so **don't change the seed files now**:
  a small script changes the numbers in the loaded data, in the core database and on both review shards together. `review_locator.booking_ref`
  points at the booking, so with only the bookings changed, My Reviews stays empty.
- [x] **#173 (test reviews, Nhật Anh), merged 27 Dec:** 35 reviews on both shards, one of them deleted. Tài compared all of them with the seed plan and with the booking list for
  Team 11; 1052 backend tests pass together with #152, #154, #176 and #177. Solved before the merge:
  [Minh's review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/173#pullrequestreview-6520796065). When the seed file was loaded a second time, a
  test review that the customer had deleted came back (`ce461e3`), and each shard counted its dates from its own loading day (`fb78558`: now from the day core loaded
  its bookings). Nhật Anh asked about "fixes from Sprint 3 testing" on #138: there are no others, so that point is done.
- [x] **Diagrams (Tài), done 27 Dec:** #177 adds `claimed_until` to `event_favorite`; it is in both data models and in the dictionary.
- [x] **Tài, Minh's new points of 27 Dec: fixed and pushed the same evening.** Each PR passes the full backend suite on its own with `dev`, and all three together (1,089 tests). Minh checks them again:
  - **#152** ([review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6520729664)): a refusal without a booking must have `bookingRef: null`; the automatic money back after a refused paid order must be the paid amount, in both orders
    of arrival; a message on the wrong topic (outcome on `payout.status`, payout on the other) must be refused. Fixed in `1cb6d76`; `dev` is merged in, so the conflict in the dictionary is gone.
  - **#154** ([review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6520754294)): an answer to "may this customer review?" without the field `reason` must be refused; `"reason": null` stays allowed for a yes. Fixed in `a8b7489` for all eight fields. Merges after #152.
  - **#176** ([review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/176#pullrequestreview-6520768742)): check the quote's end time again right before saving the order; don't ask for the room list when only the provider name is missing. Fixed in `006b96e`.
- [x] **Tài, Minh's second look (27 Dec, evening): fixed and pushed 28 Dec.** Tested with `dev`: #152 alone 1,060 backend tests, with #154 1,112, with #176 1,133, all pass; also tried in Docker with the fake Provider Portal.
  - **#152** ([review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6522425329), [answer](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8127128952)): an outcome sent on the wrong topic first and then correctly is now applied; our answers on `cp.responses` have `correlationId` as
    their key; every field of External §7e must be there, `null` only where the contract allows it. The conflict in `infra/docker-compose.yml` is solved.
  - **#154** ([review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6522445777), [answer](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#issuecomment-8127129361)): our stub reads the clock once. The new #152 is merged in.
  - **#176:** `dev` is merged in, no code change, all checks green.
- [x] **Tài, Minh's third look (28 Dec, morning): fixed and pushed the same day.** With `dev`: #152 alone 1,074 backend tests, with #154 1,138, all pass. #176: 886 of 887; `KafkaBookingTest` failed once and passed alone (#152 fixes its timing).
  - **#176** ([review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/176#pullrequestreview-6525449230)): a room on the sixth page of Team 11's search or later wasn't found. We read all pages now, until the 5 seconds are over.
  - **#152** ([review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6525488467)): (1) an `outcomeId` that looks like one of our own names in `inbox_message` got "already recorded" and was lost, so
    outcomes are saved under `outcome:` now; (2) news that says two things at once, like `CONFIRMED` with a refusal reason, is set aside; (3) a booking number is counted in characters, and a control character is refused.
  - **#154** ([review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6525507624)): an ID as Base64 or a date with a time was accepted in the answer to "may this customer review?". Now only the forms of the contract. The new #152 is merged in.
  - **#66** ([review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/66#pullrequestreview-6525526225)): the key of a rating request, `SENT` and `UNKNOWN` during the resends, and five small text points.
- [x] **Tài, an empty transfer number in #152, fixed and pushed 28 Dec, evening** ([Minh's point](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6529000837), 28 Dec, evening). Team 11 may send `payoutRef` as `null` while the money is on its way. If they sent an empty text instead, we saved it as a number. The real number then looked like a second transfer and was refused, so the payout stayed `PENDING`.
  The check for a second transfer (below) made it worse. Now an empty or blank `payoutRef`, or one with a control character, is refused for every status, before anything is saved, also for a message that comes before its booking. `null` stays allowed. All 1,253 backend tests pass with both on `dev`.
- [x] **Minh approved [#152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6570222299) and [#154](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6570310139) on 31 Dec** after rechecking both findings from 30 Dec ([#152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6562524986), [#154](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6562548476)). Fixed and pushed on 31 Dec ([answer on #152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8241230796), `a07ebef2`; [on #154](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#issuecomment-8241231349), `25fea3f8`). 1,150 backend tests pass with #152 alone; 1,317 backend and 756 frontend tests with `dev`, #152, #154, #171 and #185 together.
  **Joint test on Thu 31 Dec:** Minh would keep the date. The connection and the catalogue run from the branch of #217. Only the booking round trip needs #152 and #154.
  - **#152:** a payout or booking message that looks like an answer (`ok: true`) was accepted and used up its `outcomeId`, so the real message was refused. Now such a message is dropped before anything is saved (Shared rules, part 2). Look at a real message of Team 11 in the joint test.
  - **#154:** a rating answer saved before this PR has no row for its IDs. If a message with another `correlationId` or key came first after the update, the resend of the original was refused. Now the saved answer always counts.
- [x] **#152 and #154, the points of 30 Dec, afternoon, confirmed by Minh the same night.** Fixed and pushed that evening ([answer on #152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8218017162), `d144dd42`; [on #154](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#issuecomment-8218017984), `cca107a0`). All 1,311 backend tests pass with both and `dev`.
  - **#152** ([point](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6558117083)): a payout with `FAILED` was accepted without a reason (`failureReason` `null`, empty or only spaces), in the answer to a cancellation (7d) and in a payout message (7e), and a corrected message came too late. Now such a message is refused, and the corrected one counts (agreement G10). `payoutRef` may still be `null`.
  - **#154** ([point](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6558138419)): after a request with a field twice was refused, the corrected one was also accepted with another `correlationId` or another Kafka key, and then the real correction was refused. Now the first `correlationId` and key count for both (External §6a).
- [x] **#152 and #154, the points of 30 Dec, morning, checked by Minh the same day** ([#152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6555194346), [#154](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6555211278)). Fixed and pushed the same day ([answer on #152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8215425561), `d635724b`; [on #154](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#issuecomment-8215426128), `cf39f725`). 1,298 backend tests pass with both, `dev`, #214, #215 and #216.
  - **#152:** (1) Team 11's answer to a cancellation was accepted without `payoutRef` or `failureReason`, and the complete one after it was ignored. Now every field must be there; `null` is fine (External §7d). (2) The limit of 512 characters counted an emoji as two. It counts characters now (Shared rules, part 2).
  - **#154:** the same rating request with a field twice got a new refusal each time. Now a resend gets the saved one, and a corrected request may still keep its IDs (External §6a, Shared rules, part 3).
- [x] **#152 and #154, an answer without the money part, and a field that is there twice, checked by Minh (30 Dec)** ([#152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6539438548), [#154](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6539508436), 29 Dec, morning). Fixed and pushed the same day ([answer on #152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8185147267), `8c47307`; [on #154](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#issuecomment-8185147955), `98e7b27`). All 1,289 backend tests pass with both and `dev`.
  - **#152:** we accepted Team 11's answer to a cancellation without `returnPayout`. That closed the request, so the complete answer after it was ignored, also when it said that the payout failed. Now such an answer cancels nothing yet, and the complete one still counts. The contract says so too (External §7d), and it now names the longest text, 512 characters, for the IDs of a message (Shared rules, part 2).
  - **#154:** booking news with a field twice in `data` was refused without an answer, so Team 11 would send it again and again. Now they get `INVALID_REQUEST` with the field's name, and the message is set aside with both values. Rating requests had the same gap (found by Tài). A field twice in the envelope still gets no answer, because we can't know whom to answer.
- [ ] **Tài (#131), with the next message to Team 11:** send them [part 10 of `team11-agreements.md`](../team11-agreements.md#10-still-open) as one reminder. It has the points from #152 and #154 too: booking outcomes and payouts without `ok`, `returnPayout` with all four fields, a `failureReason` for every `FAILED` payout, the longest text of 512 characters, and how to correct a rating request. The first three matter for the joint test: without them we can't use the message, and the customer keeps seeing the old state.
- [x] **#152 and #154, a zero character in Team 11's message, confirmed by Minh (29 Dec)** ([Minh's point](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6533375480), 28 Dec, night; [answer on #152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8160954206), `1731404`; [on #154](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#issuecomment-8160954868), `7fdc0d0`).
  Fixed on 29 Dec. PostgreSQL can't save that character, so the first save failed and Team 11 got no answer. Now the message is refused before that save with `INVALID_REQUEST` and the field's name, set aside as readable text, and a corrected one with the same `outcomeId` counts. Team 11's answers to a booking and to a cancellation had the same problem. Also refused now: ids over 512 characters and years outside 1970 – 9999, which the database can't save either.
  All 1,274 backend tests pass with `dev`, #152 and #154 together. The joint test on Thu 31 Dec needs both on `dev`.
- [x] **#152 and #154, the empty transfer number, confirmed by Minh** ([answer on #152](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8156283988), `597dd8f`; [on #154](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#issuecomment-8156284701), `f7c2117`). #154 only takes this fix over; [nothing else is open there](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6529081955).
- [x] **The last fixes in #152 and #154, checked by Minh** (28 Dec, evening). All 1,243 backend tests pass with both on `dev`. #152 merges first, then #154.
  - **#152** ([point](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6527917287), [answer](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8145728931)): news about a second money transfer replaced the first one, which was still on its way, and told the customer that the money is back. Now the second one is set aside; a new transfer number counts only after the first has failed.
    The check that failed once on GitHub counted the log errors of other tests too; it now counts only errors about its own order.
  - **#154** ([points](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#pullrequestreview-6527962823), [answer](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/154#issuecomment-8145729624)): with `"eligible": false, "eligible": true` in one answer, our reader kept the last value, so it was a yes. A message that has a field twice is now refused, for every message from Team 11. The fix of #152 is merged in.
- [x] **The fix before that in #152, checked by Minh** ([one point](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#pullrequestreview-6527217502), [answer](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/152#issuecomment-8144248494), 28 Dec). After `NOT_FOUND` or `INVALID_REQUEST` the money is returned by hand, so a payout message for such an order is set aside: nothing is saved, and the customer isn't told that the money is back.
  #154 has the same fix and merges after #152. All 1,164 backend tests pass with both. #176 and #66 are approved and merged ([#176](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/176#pullrequestreview-6526935596), [#66](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/66#pullrequestreview-6526937448)).
  - #152: a returned amount can't change any more; two different refusal reasons are set aside; a payout with an impossible booking number doesn't wait; no `failureReason` unless the payout failed.
  - #154: Team 11's date needs a year with four digits, and the time zone must be a known name, before we look at our own bookings.
- [x] **Minh approved the updated [#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6570345650) on 31 Dec.** Minh approved both on 30 Dec, night ([#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6563190153), [#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#pullrequestreview-6563193821)), after Nhật Anh's last fixes ([#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#issuecomment-8225652335), [#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#issuecomment-8225653004)).
  Tài then fixed Minh's small remark in #171 ([31 Dec](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#issuecomment-8241202542), `d39ec615`), which cleared the earlier approval. Notices with the same time are sorted like the inbox now, by microseconds and then by `notificationId`.
- [x] #171 is merged before #185, both on 1 Jan.
- [x] **#171 and #185, the points of 30 Dec, afternoon:** Nhật Anh fixed them the same day ([#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#issuecomment-8216396210), [#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#issuecomment-8216397006)). Both have the `dev` of 30 Dec and a green CI.
  - **#171** ([point](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6557514275)): with #216, three tests of `BookingTable.test.jsx` failed, because the button "View" has a longer name now. Fixed in the test only.
  - **#185** ([point](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#pullrequestreview-6557540737)): when Premium ends and is renewed in another tab, the bell counted an old event notice again, but the Unread list didn't show it. Now the open tab is loaded once more from its first page when Premium starts again. An older page that was on its way is dropped then; **Load more** brings it.
- [x] **Nhật Anh, Minh's points of 28 Dec, evening, and of 30 Dec, morning, fixed** ([#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#issuecomment-8213746785), [#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#issuecomment-8213747397)):
  - **#171** ([point](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6529243097)): going back in the browser to the Premium payment page with `resume=true` sends a payment request without a click, and it counts as a new try. The payment button should say itself that it is a new try; test the way back and the button separately. The point before it (a click on the bell, [review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6529114349)) is [fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#issuecomment-8147604925) in `ae86ff9`.
  - **#185** ([first review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#pullrequestreview-6529144284), [after the merge of #171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#pullrequestreview-6529262640)): (1) marking an older unread notice as read lowers the number on the bell, although only the new notice was counted; (2) when two membership checks overlap, the older answer can still change the header. It also needs the new fix of #171.
- [x] **#171 and #185, Minh's points of 28 Dec, afternoon, fixed the same day.** The push removed Minh's approvals.
  - **#171** ([point](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6528257744), [answer](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#issuecomment-8146048375), `582e969`): an old answer of the inbox could bring event notices back after they were removed.
  - **#185** ([point](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#pullrequestreview-6528295028), [answer](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#issuecomment-8146049807), `03bf103` and `58daf76`): a late answer of the membership check set the bell to 0 although a new booking notice was there. The same happened in two more cases, which are fixed too. In Nhật Anh's run, 654 frontend tests pass.
  - **Not blocking, Minh's note on `session.js`:** a customer who tries again by hand while a check in the background is running gets the same refusal once more; the next try works. The rule against automatic repeats stays.
- [x] **Nhật Anh, the conflict of #171 and #185 with #100, solved 28 Dec** (`41d0e58`, `bb26d67`): both change `frontend/src/modules/auth/services/signOut.js`. Take #100's version and add the waiting time of #171; Minh wrote the solution [on #171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6527255291). Then run the frontend tests again and merge #171 into #185. Approved by Minh: [#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6527469127), [#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#pullrequestreview-6527471040).
- [x] **Nhật Anh, Minh's four points of 28 Dec, midday, fixed the same day** ([#171](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6526254885), [#185](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#pullrequestreview-6526269035)). Tài read the code: all four are real, none loses data or shows another customer's data ([comment with the order](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#issuecomment-8142224584)).
  - #171: signing out asks for a new token although the waiting time isn't over; and a click on any button allows a new try, also a button that has nothing to do with it.
  - #185: the membership check has no time limit of its own (in Docker nginx ends it after 60 seconds); and after a failed check, a new booking notice brings back a bell number that still counts the hidden event notices (contract 9a.1: drop old counts).
- **All ten open PRs tried together (Tài, 28 Dec, midday),** on `dev` at `7231e34`: #66, #100, #101, #152, #154, #171, #176, #183, #185 and #187. No conflicts; 1,200 backend and 628 frontend tests pass.
  In Docker and Chrome, with the fake Provider Portal: live notices (confirmed, cancelled, money returned, refused, connecting again after a backend restart), the 60-second Premium check, writing and editing a review,
  and Google sign-in with a stand-in for Google's servers. **Not covered:** a real Google login, a real Stripe payment, Team 11's side.
- [x] **#100 (Google sign-in, Minh), merged 28 Dec:** backend approved by Tài, account pages by Edward. Two small additions, pushed: the names of the two keys in `infra/.env.example`, and a comment in `nginx.conf` moved back to its own block.
  It stays off until the two Google keys are set. Edward takes two small points into the UX check: the new messages are missing in the page plan, and they need the error style. The clean-up job for unfinished registrations stays off in Milestone 2.
- [x] **#190 (Minh, after #101), merged 28 Dec:** tests and docs for Nhật Anh's three small points (README sentence, a test with the real check for event notices, which Docker setup switches the socket on). Checked by Tài 28 Dec (50 tests pass with `dev`). Nhật Anh approved it twice, GitHub dropped the approval each time, so Tài used the admin bypass ([reason](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/190#issuecomment-8144398959)).
  #101 itself (live notices, backend) is merged (28 Dec).
  - Live notices stay off in the normal stack. `compose.full.yml` switches them on, so the Docker evidence uses the full setup.
- [x] **#189 (Minh, joint test checklist, #139), merged 28 Dec, checked by Tài:** its SQL check ran on our seed, dated 29 Dec: 42 of 42 bookings are the same as in the list for Team 11. One change: the Docker project is `rscp-joint` there too, as in `docs/setup/full-stack.md`,
  because a second name would mean a second database, filled on the wrong day.
- [ ] **Tài, when Team 11's login is here:** add the commands for the connection check on `test.cp-pp` to `docs/setup/139-joint-test.md`, part 2, step 3.
- [x] **#187 (Nhật Anh, two small points from the PR #94 review), merged 28 Dec, checked by Tài:** tried in Chrome on desktop and phone width.
- [ ] **Tài, small:** `KafkaPartnerClientTest.anAnswerThatComesAfterTheCustomerLeftClosesTheRequest` failed once when the machine was very busy (the first resend was already due). It passes alone and in the next full run. Give it more room.
- [x] **#171 (Nhật Anh, live notices), merged 1 Jan, lead check done 27 Dec** ([Tài's comment](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#issuecomment-8120626863)): tried in a real browser with #101 and the fake Provider Portal. Confirmed,
  cancelled, money returned and refused all arrive without a reload, and the page connects again by itself after a backend restart. #174's look is kept. Tài pushed one small fix (`93bf789`: when the
  service for a new token was busy once, live notices stopped until the next page load). **Minh confirmed the three old points and found two new ones that block the merge** ([review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6522182341)):
  - (1) When the service for a new token is busy (`429` or `503`), the page must not ask again by itself: the customer does, or a new token comes. This changes Tài's fix `93bf789` too.
  - (2) Opening or refreshing the inbox must check the membership first, and event notices that wait in the buffer must go when Premium changes.
  - (3) Also to fix: an older answer with the unread count must not overwrite a newer one after "mark as read".
  - **All three fixed on 28 Dec; Tài looked again** ([comment](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#issuecomment-8136106375)): 15 of the new tests fail on `93bf789` and pass now.
  - **Minh's next look, 28 Dec** ([review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/171#pullrequestreview-6525539222)): with a notice in the buffer, a busy token service still gets a second request; and an older unread count can bring the bell back to 2 after event notices were removed. Nhật Anh pushed his answer the same day (`2720c6e`); Minh checks.
  - **Tài, done 1 Jan:** §5.3 of the reviews, events and notifications page plan names `docs/plans/security/42-websocket-plan.md` now.
- [x] **Nhật Anh, the 60-second Premium check, merged 1 Jan** (card #130, [decided 27 Dec](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/130#issuecomment-8120622229)): PR #185, opened 28 Dec, Minh reviews, merge after #171. While the page is visible and the customer is
  Premium, it checks the membership every 60 seconds, and event notices go away when Premium has ended. Today they stay until the customer comes back to the tab.
  - **Tài's lead check, 28 Dec** ([comment](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#issuecomment-8136106886)): tried in Chrome with #101. Premium ended, and the event notices were gone after 59.5 s. The page asks only for the membership, once a minute, and nothing for a Standard customer.
  - **Minh decides whether to fix it in #185, rare:** the connection has just dropped, the token has expired and the service for a new one is busy. Then the 60-second check asks for a token, and the reconnect asks a second
    time by itself. The contract (§2) doesn't allow that.
  - **Minh's answer, 28 Dec** ([review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/185#pullrequestreview-6525547877)): fix it, also in #171 if that is easier; and the 60-second check must go on while the inbox is still loading. Nhật Anh pushed his answer the same day (`7c52e01`); Minh checks.
- [x] **#159 (resend the activation email, Minh), merged 28 Dec (`49709a2`):** Nhật Anh reviewed the email part, Tài the account part ([approval](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/159#pullrequestreview-6522717817)). 865 backend tests pass with `dev`, and seven extra tests: a resend and an activation at the
  same moment in both orders, a save that fails, the one-minute limit, odd addresses, disabled and admin accounts. Minh fixed Nhật Anh's three small points in `daf008a`. No conflict with #100 and #101.
- [x] **Tài, three corrections in the Internal contract, found with #159 (done 28 Dec):** (1) the resend endpoint also answers `503` while the feature is switched off (Nhật Anh); (2) the minute counts from the
  registration, also when that first email failed, so a customer who asks again at once gets `202` and no email; (3) the register example uses `liv.parker@example.com`, but CP-REG-M02 allows no dot
  before the `@`, so the example itself gets `400`.
- [x] **Tài, done 28 Dec:** add `CP_NOTIFICATIONS_ACTIVATION_ENABLED=true` to `docs/setup/full-stack.md`. It is off by default, and then every resend answers `503`. The Mailtrap login was sent to everyone (28 Dec).
- [x] **Fake Provider Portal, #181 and #182 (Edward), merged 28 Dec** (`20260f1`, `bb6116f`). Edward fixed all of Tài's points of 27 Dec ([#181](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/181#pullrequestreview-6521092639), [#182](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/182#pullrequestreview-6521136929)).
  Tài checked them again: 44 and 64 tests, and in Docker with #152, #154 and #176 every message in both directions. After a restart of the fake, the same dates now get a new booking number, so the
  database doesn't have to be reset. Both with the admin bypass: GitHub dropped the approval by itself (reason on the PRs).
- [x] **#183 (Edward, payment result page after the back arrow on Stripe's page), approved by Nhật Anh and Tài, merged 28 Dec:** Tài asked for changes on 28 Dec ([review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/183#pullrequestreview-6522929254)): the address alone (`cancelled=true`) makes the page
  say "Nothing was charged", also when the customer did pay. Ask the backend first. Nhật Anh reviews it too.
  - **Edward did all three points and Nhật Anh's remark** (28 Dec, `b0c1d57`): "Back to payment" is gone when the 15-minute price hold is over. Tài read it again: 484 frontend tests pass with `dev` and #191.
- [x] **#191 (Edward, #87), merged 28 Dec: the right message after a phone login without a country code.** Tài read it: it matches the backend, which reports the error on `phone`. Nhật Anh approved it.
- [x] **Edward, done in PR #221 (merged 1 Jan), a finding of Nhật Anh on the payment page (29 Dec)** ([on #86](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/86#issuecomment-8189024581)): when **Pay with Stripe** gets a `503 AUTH_DEPENDENCY_UNAVAILABLE`, `startAttempt` in `usePaymentCheckout.js` has already replaced the key of the open purchase. The next click gets `409 PAYMENT_IN_PROGRESS`, and the customer can't get back to the open Stripe page. Nobody is charged twice. Put the old key back after this `503`, as after a 4xx. Check booking payments too: they use the same function.
- [ ] **Edward, open PRs of 28 Dec:**
  - **#192 (#132, event notices over Kafka):** [Tài's review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/192#pullrequestreview-6528089220), one point: a zero character in a hotel or room name means that the customer gets no notice at all; skip only that hotel. Small: the data dictionary shows `:` in `aggregate_key`, the code uses `/`. All 1,173 backend tests pass with #152 and #154.
    **Next (1 Jan, #152 and #154 are on `dev`):** Edward does the fix and the merge of `dev` in one push, then Tài approves. The review has the tested solution for the conflict in `BookingMessages` and `SavedRequests`. After that merge, an unanswered cancellation must still be given up.
    **Tài, after the merge of #192:** two lines in the diagram write-ups still say "draft PR #101" (`BE-component-diagrams.md`, end of the notification part; `CP-backend-container.md` §3.3), and the table "What is built" in `CP-backend-walkthrough.md` still shows 28 Dec. #192 changes the same places, so they wait; #101, #152, #154 and #171 are merged.
  - **#194 (#134, admin events page), merged 28 Dec, the three small points in #214 (merged 30 Dec):** [approved by Nhật Anh](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/194#pullrequestreview-6527659290) with three small points: an edited event can show twice after "Load more", the edit form opens out of view, no message when the cities can't be loaded. Tài [tried it in Docker and Chrome](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/194#issuecomment-8146762639); the results are [on the card](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/134#issuecomment-8146779342), which is Done.
  - **#195 (#87, send the activation email again), merged 1 Jan:** [two points from Minh](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/195#pullrequestreview-6527561082): the waiting time is lost when the sign-in field changes or the customer signs in again. [Fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/195#issuecomment-8146236904) 28 Dec. **Open, [Minh's second look](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/195#pullrequestreview-6529171505)** (28 Dec, evening): the first minute after registering is lost when the customer changes the page; the message for one address is shown under another one. Small: a wait that is over shows its full time for a moment. [Tried again on 30 Dec](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/195#pullrequestreview-6555244415): all three still happened. Edward fixed them on 31 Dec, and Minh approved on 1 Jan.
  - **#197 (#87, profile follow-ups):** [two points from Minh](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/197#pullrequestreview-6527562649): **Save** is on while the profile is read again, and an old value that nobody edited can be sent again. [Fixed](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/197#issuecomment-8146237591) 28 Dec. **Open, [Minh's second look](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/197#pullrequestreview-6529192707)** (28 Dec, evening): a phone number typed while "Reload profile" is offered is overwritten; a form that is already closed still reads the profile after a failed save. [Tried again on 30 Dec](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/197#pullrequestreview-6555268590): both still happen, and one more: a save that was refused because the sign-in ran out is treated like one that may have been saved. Edward fixed these on 1 Jan; Minh has [one point left](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/197#pullrequestreview-6581074906), and `dev` has to be merged in (#171 is there).
  - **#196 (#86, payment follow-ups), merged 28 Dec:** [approved by Nhật Anh](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/196#pullrequestreview-6527803308), [tried by Tài](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/196#issuecomment-8146763270). Only a secure payment address is opened, and the result page keeps asking after a 408 or 429. Not tried with a real Stripe payment.
  - **[#201](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/201) (#145, phone calling codes), merged 28 Dec:** the list had only 8 countries, now it has all 245 regions with a code, by country name. [Approved by Tài](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/201#pullrequestreview-6533414806): every code matches the backend's library. Tài pushed one small fix: on a phone only about five digits of the number were visible, so in a narrow form the number goes under the code.
  - **[#202](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/202) (#145, UI review), merged 28 Dec, the two small points in #214 (merged 30 Dec):** a gold button to upgrade on the profile page, a shorter header on a phone, links that look like links. [Approved by Tài](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/202#pullrequestreview-6533391204) with two small points: on a phone the menu doesn't slide to the current page, and the page plan (`account-pages-layout.md` §2.1) should say that the membership badge isn't in the header on a phone. In #195, Edward also underlines the "Back to sign in" link.
- [x] **Nhật Anh, three small points from Edward about your pages, decided 30 Dec** ([comment](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/202#issuecomment-8154634412), 28 Dec), for the UX check (on card #205): the text a Standard member sees on the events page; "favorites" or "favourites", one spelling for the whole site; the titles in My bookings in title case or not.
  Decided: without Premium the page says "Regional events are available with Premium."; "Favourites" everywhere, the Australian spelling, with a capital F; the titles stay as in the SRS, "Pending and Active" and "Not Reviewed".
  - **[#214](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/214) (#134 and #145, the small points above), merged 30 Dec:** also the menu on a phone slides to the open page. Tried by Nhật Anh in Docker and by Tài in Chrome. Tài pushed one small fix: **Edit** again on the open event brings the form back into view.
  - **#200 (#87, Google sign-in messages), merged 28 Dec:** the messages get the red error banner, and the page plan lists them. These are the two small points of the #100 review.
- [ ] **Minh (#205)** to repeat the [UX and keyboard checks](../ui-ux/ux-checks.md) after #135 and the live inbox changes. Proposed follow-ups for Nhật Anh cover three dialogs, image fallbacks, booking action names and the quote timer. First list merged on 29 Dec (PR #213). [Tài's answers](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/213#pullrequestreview-6544825079):
  - **Edward, ratings in the fake Provider Portal, done in PR #220 (merged 1 Jan):** the details page is right, it counts our test reviews. Search shows fixed numbers from `tools/fake-pp/src/main/resources/fixtures/providers.json`. Set them to our numbers: Saigon River Boutique 4.0 (24 reviews), Ben Thanh Guesthouse 4.3 (4), Harborview Hostel 3.7 (3), Bondi Coast Suites 4.3 (3), Yarra Laneway Inn `null` (0). The order of the event suggestions changes with them, so `EventSuggestionsTest` changes too.
  - **Nhật Anh, done 30 Dec ([#216](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/216), merged):** the stars (`items-start` in `RatingGrid.jsx`), pictures that can't load, the names of the View buttons, and the quote timer. Tài pushed one small fix: a second price hold is read out too. **Minh:** the timer still needs a check with a real screen reader. The three dialogs are open.
  - **Edward (#135) and Nhật Anh, three dialogs:** Tab leaves the dialog, and the focus doesn't go back to the button that opened it. One shared headless dialog could fix all three.
- [x] **#199, Edward's feedback on the Sprint 5 plan, merged 28 Dec.** Tài's answers are in the plan's table. For #135 we need four headless parts: two common elements, and two business components that are headless themselves (FE-U01).
- [ ] **#136 event reminders (after PR #177):** no reminder goes out until #132 (PR #192) adds the sender, and none is lost before that. Docker evidence for #136 comes after #132.
  The line in §5.5 of the events design (a favourite without Premium is claimed again every 5 minutes, on purpose) comes with #171 (`9bf3c69`).
- [x] **The field name in the quote (asked 27 Dec):** it is `quantityAvailable`, in the contract (External 7a), in the code and in #180. The fake partner
  plan still had the old name; corrected.
- [x] **Two small follow-ups from Minh, merged 27 Dec (approved by Tài):** #167 (`96b3ef5`: `Retry-After` with every 503 of the profile, answers Edward's point on #153; the contract row changed in #163) and #168
  (`2452663`: README, how to update nginx, answers the point on #157; Tài added how to force a new backend IP).
- [x] **Tài, lead checks, in this order:**
  1. Done 26 Dec: #153, #157, #164, #158 (approved by Tài), #146 and #147 are merged.
  2. Done 26 Dec: #162 is merged (`8eb8ebe`). Tài solved its small conflict in `BookingTable.jsx` on Nhật Anh's branch (`71d1fd9`).
  3. Done 27 Dec: #165 is merged (`803fd2f`). Tài pushed the fix Nhật Anh had asked for (the review count link keeps the hotel's name and logo; `5c6fe15`) and
     used the admin bypass. #166 is merged too (`383b293`, approved by Tài).
  4. Done 27 Dec: #160 is merged (`a165bf8`). Tài solved five small conflicts in this file on Minh's branch.
- [x] **Minh, small points from Edward's approvals (done 27 Dec, PRs #167 and #168):** #153: send `Retry-After` with the new 503, as the avatar jobs do, and a comment that the shared handler
  answers with a profile code for every upload. #157: a line in the README (or Dependabot) so that the pinned nginx version gets its security updates.
- [x] **Edward (done 27 Dec, PR #174):** the pages of #162 use `Panel` and `PageHeader`, and `slate-100` has a theme colour, so a read notice is ivory.
- [x] **Edward (#134), done 28 Dec (PR #194):** an admin goes straight to `/admin` after signing in.
- [x] **Tài, done 27 Dec:** the Milestone 2 diagram work is on `dev`.

### Full check of the documents, 28 Dec

Tài compared every document of this repository with the code on `dev`, the open PRs and Team 11's answers. Corrected in the documents themselves: the contract, the
setup guides, the Kafka and fake-partner plans, the data dictionary, the diagram write-ups, the design plans and the page plans. What is left for the code:

- [x] **Edward, #87:** the field name after a phone login, done 28 Dec (PR #191).
- [ ] **Tài, small (from Edward's note on #133):** when a card was declined and the page then runs out, the order keeps `card_declined: insufficient_funds` instead of `checkout_expired`. Decide
  whether that is fine; the customer sees the real reason either way.
- [ ] **Edward, small:** the fake Provider Portal answers `NOT_FOUND` for an unknown city; Team 11 answers an empty list (28 Dec). No effect on us, because we never ask for a city we don't know.
- [x] **Edward or Nhật Anh, small, done 30 Dec (Nhật Anh):** `infra/.env.example` says now that registering answers `503` without the Mailtrap login: the account is saved, its email is not sent.
- [ ] **Everyone who tests emails:** Mailtrap's free plan takes about one email every 10 seconds; several at once are tried again later, so wait before you report a missing one.
- The open question about the SRS's second (redundant) rating service is [below](#checks-and-reviews): Tài and Minh decide.

### Plans moved to docs/plans, 28 Dec

The folders `backend`, `frontend`, `data`, `infra`, `review` and `security` are now inside `docs/plans/`. File names are the same, and all links are updated.
**A new plan goes to `docs/plans/<area>/`.** Older cards still name the old path, e.g. `docs/data/…`: read it as `docs/plans/data/…`.

- [x] **Tài, #152, #154 and #66 (done 28 Dec):** `dev` merged in, their new plans moved to `docs/plans/` and the links corrected.
- [x] **#100 and #101:** Minh corrected the plan links in `docs/setup/google-sign-in.md` and `docs/setup/live-notifications.md` himself (checked 28 Dec).
- [ ] **Tài, small, possible since 1 Jan (#152 and #154 are merged):** comments in 13 Java files, `infra/docker-compose.yml` and the fake Provider Portal still name the old path. Correct them together in one small PR.
- **Don't correct the old path in the SQL files.** Flyway compares every migration with the one it already ran, comments included: a changed migration stops the
  backend from starting, and a changed seed file is loaded again.

### Checks and reviews

- [ ] **Full check of 26 Dec (Tài): board, cards, contracts, requirements and all open PRs together.** What it found:
  - **New card #161 (Tài, Minh reviews), needed before the joint test:** the test data loads only with the `dev` profile, but #141 refuses
    `dev` on Team 11's broker, so we would start with an empty database. Also, `compose.reviews.yml` (#99) and
    `compose.live-notifications.yml` (#101) both set `SPRING_PROFILES_ACTIVE`: used together, only the last one is on. **Built, PR #169,
    merged 27 Dec.** Tested again with everything on, and Done (1 Jan).
  - **Merge order for the new tables: #150 (merged 26 Dec) → #99 → #156.** Another order gives a migration with an older number than one already
    applied, and Flyway refuses to start.
  - **Done 28 Dec (PR #191, Edward).** ~~Edward (#87):~~ phone login without a country code showed "Can't reach RoomScanner": `useLogin.js` looked for the
    field `callingCode`, but the contract and the backend report it on `phone`. The mock sent `callingCode`, which hid it.
  - **Done 27 Dec (PR #172, Edward).** ~~Nhật Anh (#89, with #152):~~ My Bookings didn't read `cancellationStatus`. After a reload, a booking waiting for its cancellation
    shows the cancel button again, and a refused cancellation never shows. The mock bookings don't have the field either.
  - **Done 1 Jan (PR #195, Edward).** ~~No page calls "resend activation email" yet.~~ The button is on three pages and waits 60 seconds after registering.
  - **Edward (#31), Minh's two points of 13 Dec on the CI are still open:** (1) after a `dev` → `main` merge, the run on `main` compares
    with `dev`, finds no change and skips all test jobs (seen again on 28 Dec after #186): set `base: ${{ github.ref }}`; (2) a missing `package.json` or `mvnw` skips the job
    instead of failing it.
  - **Tài and Minh to decide:** the CP SRS (interface table, no ID) says Ultimo rating requests continue through a redundant service when
    the primary fails. No card has it.
  - **Cards corrected:** #125 (reviews from the first day of the stay, not only finished bookings), #132 and #136 (`event.favorited` goes out
    only when the notice is due; #136 decides when, #132 sends it).
- [x] **Minh's reviews of 25 Dec (night), all done and merged:**
  - **#152:** done 27 Dec, see [above](#after-the-merges-of-26-dec).
  - **#154:** done 27 Dec, see [above](#after-the-merges-of-26-dec).
  - **#116:** done 26 Dec (`071d442`): the Kafka message keys next to the examples; the WebSocket close code 4410 for a missed pong; the
    rating batch rule marked as waiting for Team 11; full evidence also when the answer is "may not review". Minh checked it; two small points are left (contract section).
  - **#70:** Minh approved the revised retry timing at `4907f14` on 26 Dec; merged 27 Dec (`a6445ee`). See the contract section for the
    remaining checks of contract lock 2.
- [x] **Minh's reviews of 25 Dec (evening), all done.** #110, #114, #140, #141 and #150 are merged, #142 was approved on 26 Dec, and #111, #149 and #151 on 27 Dec. All are merged.
  - **#111 (Nhật Anh, with Edward as owner of Events):** a customer can remove a favourite while its event is being announced, and
    still gets the notice. Check and delete need one lock order, with a test for both orders.
  - **#114 (Tài):** done and merged 26 Dec.
  - **#141 (Tài):** done 26 Dec: a reply whose `ok`, `data`, `error` and `sentAt` don't fit together is refused; `cp.events` is created and
    the listeners join also when the broker starts much later; Team 11's certificate goes into `infra/certs`, mounted read-only.
    Merged 26 Dec. What follows from it:
    - **#152 (Tài), when it takes in #141 (done in #149 and #151, 26 Dec, and in #152, 27 Dec):** a refused reply now names its request (`BadPartnerMessageException.correlationId()`).
      The listeners must use it: a customer's question gets `PARTNER_UNAVAILABLE` at once, a booking or a cancellation becomes "unclear",
      and we stop asking. Without it five of their tests fail, although Git shows no conflict. Tried in a combined copy: all pass.
    - A Kafka test can fail once with "Text file busy" (a timing problem in the test library): run it again. The two Kafka tests of
      #141 try twice by themselves (`withStartupAttempts(2)`); #149, #151 and #152 have the same line now.
    - Not tried yet: a real `SASL_SSL` connection, because we don't have Team 11's address and certificate (with the joint test, #139).
  - **#142 (Nhật Anh):** done 26 Dec: rule 2 only accepts a real `XxxInternalApi` interface or a record inside it. Minh approved it.
  - **#149 (Tài):** done 26 Dec: every answer is checked before we use it (required fields, whole amounts, USD only; otherwise 502), a slow search stays
    504, and a test creates an event with Kafka on. Two more points came on 26 Dec, see [above](#after-the-merges-of-26-dec).
  - **#150 (Tài):** done 26 Dec: a payment settles only its own order or purchase; the time paid is always the charge's time, also
    from the webhook; an order that is not in USD is refused with `409 ORDER_EXPIRED`; the pretend gateway no longer calls a
    real Stripe page expired. Minh and Edward approved it on 26 Dec. What follows from it:
    - **#116:** done 26 Dec: 7i says that the webhook takes the time paid from the charge, and 7b that an order not in USD gets `ORDER_EXPIRED`.
    - **#152 and #154:** small conflicts when they take in this and #140 (`application.yml`, `StripeWebhookFlowTest`, the backend
      README, `StubPartnerClientTest`). The new room names in `StubBookingTest` come with #151.
  - **#151 (Tài):** done 26 Dec: the first answer must have version 1 and hold the paid number of rooms; a send counts only when Kafka has stored it;
    `backend/README.md` has one tested step for an order that became `UNKNOWN`; the plan says how to find old paid orders. Merged 27 Dec.
- [ ] **PR #154 (#127, Tài; Minh reviewed), merged 1 Jan:** reviewed stays in My Bookings, and `BookingPaymentApi.checkReviewEligibility`.
  The Docker evidence is on [#127](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/127#issuecomment-8278503790) (1 Jan), the card is Done. Still open: `BookingReviewReadApi`
  becomes required once reviews run in every profile.
- [x] **PR #153 (#83 follow-up, Minh; Edward approved, lead check Tài; merged 26 Dec):** the two small points from the PR #97 review below.
- [x] **Minh's small point on #110 (Nhật Anh), done 30 Dec:** the stub refuses a negative cursor like any other bad one. Cursors from the real PP are still passed on as they are.
- [x] **Minh (small follow-up from the PR #97 review, 24 Dec; done in PR #153):** (1) give `S3Client` a call timeout, so a
  stuck RustFS can't hold an upload for long (only the delete has one); (2) `MultipartException` always answers 400
  "Expected one file": our own read or disk errors should be a 5xx.
- [x] **PRs #112 and #113 (#84, #85), Edward:** both merged (23 and 24 Dec) with every point from the reviews in.
  **Decided 22 Dec:** a repeated purchase key on a finished purchase answers 201 with its status and no `checkoutUrl`
  (#86 already goes to the result page); it belongs in 5a of contract lock 2 (#116).
- [x] **Edward (#124, Sprint 4; moved from Tài 23 Dec), merged 27 Dec (PR #179):** the Premium-expiry job (`claimExpiredPeriods` → `notifyPremiumExpired` →
  `markExpiryNotified`). It runs every hour, so the notice comes on the day Premium ends. Docker evidence: set `CP_PREMIUM_EXPIRY_CRON` to `*/10 * * * * *`.
- [x] **Module rules check (#102, Sprint 4 day 1; merged 27 Dec, PR #142):** Nhật Anh's findings (19 Dec) showed the module rules were checked
  only by reviewers. Decided 20 Dec: an ArchUnit test (option A), repositories stay in `repository/`; rules in
  `docs/team-rules.md` §2. Nhật Anh, agreed at Sprint 4 planning (23 Dec), reviewer Minh. PRs #90, #91 and #93 are merged, so it can start.
  **No Java Modules (decided by Tài, 20 Dec):** the automatic check is enough for Common Requirements §5.2, which asks
  for enforcement but names no tool; we don't add `module-info.java` or split the backend into Maven modules.
- [x] **Tài, right after PR #142 (#102):** `docs/team-rules.md` §2 now has the three details the test settles (27 Dec): `shared` also uses a module only through
  its `api`; controllers may use `shared`, and a record inside an `XxxInternalApi` counts as part of it; the rules are checked by `ModuleRulesTest`, not by hand.
- [ ] **Everyone, once (#143 merged 24 Dec):** reset the local database so the seed loads in USD: in `infra/`,
  `docker compose down -v`, then `docker compose up -d`. This deletes your local data.
- [x] **Tài (#131, from Edward's PR #143 review; done 25 Dec: four in the contract files and agreement of PR #116 and in `team-rules.md`; the Milestone 1 data dictionary stays as it was handed in):** the contract files, the data dictionary and the CP–PP agreement still
  list seven amenities on `dev`; make it four everywhere in contract lock 2 (the Milestone 2 data dictionary already has four, 25 Dec).
- [x] **PRs #146 and #147 (Edward, opened 24 Dec; Tài and Nhật Anh reviewed; merged 26 Dec):** #146 (theme and shared parts, #145) merges
  first; #147 (homepage, #144) is based on its branch and then moves to `dev`. 26 Dec: Edward fixed Nhật Anh's three points on #146 and
  Tài's four on #147, and Nhật Anh approved both.
- [x] **Edward (small, from Nhật Anh's PR #148 review):** `docs/plans/frontend/payment-premium-pages.md` still said
  "USD 100 / year" and "total USD 100"; the pages now show "$100". Fixed in PR #164 (approved by Nhật Anh, merged 26 Dec).
- [x] **#145 (UI/UX polish, Edward; added 24 Dec with #144 homepage), Done 30 Dec:** Tài agreed Edward's list on 24 Dec; the scope is on
  the card. First PR early: theme, shell and shared parts, so #137 and #134 can use them. **Deferred:** the night theme,
  until every page uses the theme colours (44 page files on `dev` use fixed ones), only if time is left. Dropped: the
  entrance gate and the gold pointer.
  Optional, from Nhật Anh's approval of #184: "Waiting for receptionist approval" takes two lines in My bookings on wide screens; a status column of about 15rem fits it.
- [x] **All open code PRs tried together (Tài, 26 Dec, drafts included; all merged since):** 304 frontend tests pass; 846 of 855 backend tests
  pass, and the other nine only ask for old room names (`OrderFlowTest`, `StubBookingTest`, `StubPartnerClientTest`,
  `SearchIntegrationTest`). The whole app also ran in Docker (not tried: Google sign-in,
  real Stripe payments, Team 11's broker). The room names are updated in #140 (26 Dec), except `StubBookingTest`, which comes with #151.
  - The four new quote fields and the name `quantityAvailable` are in #149 since 26 Dec.
- [x] **Minh (#99):** ReviewController now uses ReviewWebInternalApi and DTOs. All seven module tests pass with #99, #142 and `dev` together (26 Dec).
  #99 merged before #156 on 27 Dec. [Docker checks for #125](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/125#issuecomment-8115588160) covered both shards on `dev`.
  Creation and My Bookings are repeated on the merged `dev` (1 Jan, [#125](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/125#issuecomment-8278506552)), with Kafka and with the partner stub.
- [x] **Tài:** reply to Nhật Anh on his module-boundary findings (posted on card #102, 21 Dec): #74 goes ahead unchanged, option A with card #102
  (can he take it?), repositories stay in `repository/`, no Java Modules.
- [x] **Account lookup for #88:** #96 provides one `AccountApi.emailOf` in every profile. A1 and A2 use their seeded addresses. The separate favourite race is fixed in #111 (27 Dec).
- [x] **Minh (#203, from the PR #91 review, 20 Dec)** checked [all five account-table points](../setup/203-account-checks.md) on 29 Dec. Tài’s two dictionary updates match the migration. The rotation order, five invalid writes and named constraints are covered. Four account suites passed 92 tests on `b09f0b31`.
- [ ] **Minh (#203)** still needs the full Docker run on fresh data, possible since #152 and #154 are on `dev` (1 Jan), including invalid input and recovery after each service outage.
- [x] **Tài (#79, from Minh's PR #103 review):** the database accepts three wrong quote / order combinations on a
  STANDARD order: a changed currency, a discount with both package fields empty, and package fields on STANDARD. G4 and
  External §7a rule them out: reject all three when the quote comes in, add negative tests, and consider a named
  database check. **Done in PR #114** (all three refused with `502 PARTNER_UNAVAILABLE`, with tests); the named
  database check is not added (still optional).
- [ ] **#79 part 1 (PR #114, merged 26 Dec):** `POST /orders`, `GET /orders/{orderId}`, `GET /bookings/me`. Design
  `docs/plans/backend/79-orders-and-bookings.md`. 2 and 3 below are done in #150.
  **Small follow-ups (Tài), from the final review. Checked in the code on 28 Dec: only number 4 is open** (a sum past 2 billion guests, so it can wait):
  1. The quote's number of nights is not compared with the dates.
  2. `expiresAt` has nanoseconds in the `POST /orders` answer but microseconds when read back (PostgreSQL); cut it to
     microseconds before saving.
  3. The latest payment and latest payout have no tiebreaker when two rows share a timestamp (add the id to `ORDER BY`).
  4. Huge guest counts (adults + children past the int limit) give the wrong 400; add up as `long`.
  5. After #82, a sign-in name that isn't a customer id gives 500 (`CurrentCustomer.of`); make it 401.
  6. No partner timeout on `POST /orders` yet (the stub answers at once): the real partner client (Sprint 4) adds it
     and `504 PARTNER_TIMEOUT`.
  7. After #112 merges: use its shared `SignedIn` instead of `CurrentCustomer` (same job). After #96 merges: check that a
     real login gives the customer's id.
  8. #79 part 2 (Stripe): call `PremiumApi.recordFailure` when a Premium Stripe page expires unpaid, or that purchase
     keeps blocking a new one (PR #112).
  9. **Done 23 Dec (`d7ee35b`):** ~~7j lists `cancellationStatus`, but `OrderDetail` (`GET /orders/{id}`)
     doesn't return it.~~ Now in 7f and 7j; Edward re-approves, Minh reviews. Add it from the latest CANCEL command, and to the 7f booking summary if Tài agrees to add it
     there (decision 1 of the contract lock).
  10. #79 part 2 (Stripe), test from Minh's #70 review: paid at minute 29, webhook at minute 36 → no second payment for
     the order.
- [ ] **Tài (data dictionary, from the PR #105 and #103 reviews):** the §8 sentence is fixed (25 Dec, Milestone 2
  dictionary): every notice has exactly one subject. Still to decide: may an unpaid purchase have `starts_at` without
  `ends_at` (the table and the dictionary both allow it today).
- [x] **Edward (#85, from Nhật Anh's PR #103 review):** take `created_at` and `notify_at` of a favourite from the same
  clock value, or a notice that is due at once can break `ck_event_favorite_notify_after_created`. Done in PR #113.
- [x] **PR #111 (#88, Nhật Anh; Minh card review, Tài lead check), merged 27 Dec:** Tài's lead check 22 Dec: 218 tests pass with `dev`;
  starter-mail and the two `infra/` lines OK; **one shared Mailtrap sandbox inbox** (Tài creates it, logins sent
  privately). Synced with #113 (`4761103`, 24 Dec): `EventApi` is required, tests use
  `@MockitoSpyBean`. Tài read the retry fix (`75b9cbb`, Minh's point of 23 Dec) and the sync, and approved from the lead
  side 24 Dec: 288 backend tests pass on `dev` + #111 + #142 + #143. **Since then:** two real emails arrived in Mailtrap on 27 Dec ([#88](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/88#issuecomment-8117520803)); a real activation email isn't tried yet (without the Mailtrap login, registering on the Docker stack answers 503). Earlier sync note: after #96, add `ACCOUNT_ACTIVATION` to
  `MailtrapEmailSender`. Minh rechecks his points 2 and 3. Merges after #96.
- [x] **Nhật Anh (#88, Sprint 4, from the PR #113 review):** `claimDueFavorites` only reads, with no claim, so two
  scheduler copies could send the same reminder. Claim the rows (for example `FOR UPDATE SKIP LOCKED` or a claimed-at
  column) when the reminder sender is built. Done in #136: a claim of 5 minutes (`claimed_until`).
- [x] **Nhật Anh (#88, from Minh's PR #104 and #105 reviews), done in #88, checked in the code 30 Dec:** use a real lower-case UUID for `providerId` in
  `NotificationViewJsonTest` and check the partner's values before saving suggestions; save the suggestions and the
  outbox row only when the notice was really inserted (not skipped by `dedupe_key`); check in the service that the notice
  belongs to the customer.
- [x] **PR #110 (#80 search, Nhật Anh; Tài and Minh review), merged 25 Dec:** opened 21 Dec, built on #107 (merged
  21 Dec).
  **22 Dec:** Minh's recheck (21 Dec) passed with two small stub cases, which Nhật Anh fixed in the last three commits;
  Minh was asked to approve. Then it merges, before #114 (both edit the partner stub).
  `/cities`, `/search`, `/providers/{id}/rooms` on the PP stub; `504 PARTNER_TIMEOUT`, `502 PARTNER_UNAVAILABLE`; guests
  limited to 60 calls a minute (`429 SEARCH_RATE_LIMITED`). Questions: (1) Minh: use `LoginSource` (#96) for the real
  address behind nginx; (2) and (3) answered by Tài 21 Dec: yes to `SEARCH_RATE_LIMITED`, yes to both partner codes for
  #79 (all three go into contract lock 2). Tài's lead check 21 Dec: 197 tests pass merged with `dev`, no blockers.
  **Nhật Anh:** fix the description (`pageSize` is only 20; the limit counts every caller, not only guests) and merge
  `dev` into the branch (GitHub shows the same false conflict as #107).
  **Minh (card review), points from Tài's check to verify and post:** (1) the limit's path check uses the raw
  `getRequestURI()` (`GuestThrottleFilter.java:56`), so an encoded path such as `/%73earch` may skip the count: test it,
  `getServletPath()` would close it; (2) add one test that the limit runs in the full app (limit 1, the second call gets
  429 with `Retry-After`); (3) small tests for empty list values (`amenities=`, `providerTypes=,`) and the room-list
  parameters; (4) Sprint 4, real PP client: give it its own HTTP timeout, because `SearchService` stops waiting after 5 s
  but the call keeps running, and its executor is never shut down.
  **Partner stub, room list (card #72, Tài decided 21 Dec):** a city or provider type that doesn't match gives an empty
  list `{ "rooms": [] }`, not an error; `404 NOT_FOUND` stays for an unknown provider id. **Nhật Anh** adds the check
  and a mismatch test to `StubPartnerClient.providerRooms` in #110 (asked on card #72). Not asked to Team 11 yet:
  check it at contract lock 2.
- [x] **Nhật Anh (#88, Sprint 4), measured 30 Dec, no index needed:** the unread count and "mark all read" will read `channel = 'IN_APP' AND read_at IS
  NULL` per customer; add a partial index for it in #88's own migration if the query plan needs it.
  With 500,000 notices, 2,000 of them one customer's, the count uses `ix_notification_customer_newest` and takes 2 to 6 ms.
- [x] **#101 (#129) deletes `NotificationLoggingPusher` itself** (checked 28 Dec); the rest is done in #88. From the first note: the #74 stubs run in **every** profile with no switch, so the real
  classes must delete them in the same PR or the app finds two beans and won't start: #88 deletes `NotificationApiStub`
  and `LoggingEmailSender` (Mailtrap), #42 deletes `NotificationLoggingPusher`. `NotificationPushEligibility` has no bean
  yet: add it in #88 before anything injects it (Minh's note on card #74).
- [x] **Tài (contract lock 2, all in the Internal contract, checked 28 Dec):** add the error codes #96 uses that the Internal contract doesn't list:
  `503 REFRESH_OUTCOME_UNKNOWN`, `403 FORBIDDEN`, `DEV_CUSTOMER_UNAVAILABLE` (dev only), `429 AUTH_RATE_LIMITED`
  (register, activate, refresh: refused before anything was written), `503 AUTH_DEPENDENCY_UNAVAILABLE` (still marked
  "proposed"). From #110 once agreed: `429 SEARCH_RATE_LIMITED`,
  `504 PARTNER_TIMEOUT`. From #114: `502 PARTNER_UNAVAILABLE` on `POST /orders` (7g), and the partner's quote (External
  7a) also returns `providerName`, `roomName`, `roomType` and `images` (ask Team 11). From #112: 5a's 201 may carry a
  finished purchase (`PAID` or `FAILED`, no `checkoutUrl`).
- [x] **Edward (#108, from Minh's #96 follow-up; built, checked 28 Dec):** `429 AUTH_RATE_LIMITED` on register, activate or refresh means
  nothing happened yet: keep what the customer was doing, show `Retry-After` and let them try again after it.
  `refreshOutcome` must not treat it as "unknown" (that ends the session), and `useActivate` needs a retry state.
- [x] **Minh with Nhật Anh (#82 / #88):** #159 adds the resend endpoint for pending accounts, merged 28 Dec, and the page is in since 1 Jan (PR #195). Still open: one real activation email that
  arrives in Mailtrap, and a lasting `CP_ACTIVATION_KEY` for an HTTPS setup. Local Mailpit checks do not establish live delivery.
- [x] **PR #97 (#83, Minh; Tài reviews backend, Edward the frontend side):** merged 24 Dec. Tài's first review 20 Dec: 88 tests pass merged with `dev`; every card #83 item is covered. Minh's fixes (21 Dec,
  `8497cf5`): the edit is saved before it is shown, at most 2 avatar decodes at once (`Retry-After` 1 s), `image/jpg`
  and bytes after the JPEG end accepted. For #87: on a 503 or a lost answer to the profile save, GET the profile
  before trying again.
- [ ] **Edward (small follow-up from the PR #97 review), in PR #197:** after a 503 or a lost answer to the profile save, the page
  repeats the same change without that GET first; the PR adds the reload.
- [x] **Edward (#87; he confirmed in the PR #97 review that `uploadAvatar` does this):** the avatar upload must send a real file name ending in `.jpg`, `.jpeg` or `.png`
  (`formData.append('file', file, 'avatar.jpg')`). The backend checks that the name matches the bytes, so a cropped
  canvas blob sent as plain `blob` gets `415`.
- [ ] **Edward (Sprint 4, from the PR #108 review), PR #197 has the tests for the guards, the refresh and the reset of the stores:** tests for `RequireAdmin` and the restoring / failed states of
  `RequireSignedIn`, a refresh refused with `CSRF_INVALID`, `useAvatarUpload` and the file-name fallback, `useRegister`,
  and the reset of the real stores on a session change; a signed-in customer opening `/login`; a comment that cookies
  and CSRF only work while `VITE_API_BASE_URL` is the same-origin `/api`.
- [ ] **Edward (Sprint 4, from the PR #109 review). The first three are done (PR #196); only the last tests are left:** check the Stripe address starts with `https:` before going there;
  keep polling on `408` / `429`; `premiumPages.test.jsx` imports a payment file directly instead of through `index.js`;
  tests for a second customer on the same tab and for key reuse after a `5xx`.
- **Decided 21 Dec (PR #109, CP-MONEY-M01):** lost, stolen and fraud declines show only `card_declined`, as Stripe
  advises; every other decline shows its exact cause. Already written in `docs/plans/frontend/payment-premium-pages.md` row 3.
- [ ] **Nhật Anh (#206; noted by Tài, #79):** the Stripe test cards are in the backend README ("try a payment"); still to add to the demo script:
  `4242 4242 4242 4242` succeeds, `4000 0000 0000 9995` insufficient funds (the demo's "exact cause" example),
  `4000 0000 0000 0069` expired card, `4000 0000 0000 0127` wrong CVC, `4000 0000 0000 0002` declined without a reason,
  `4000 0000 0000 0077` succeeds with the money available at once (needed to show a return). Check them against Stripe's "Testing" page.
  Test mode only, no real money; the card is typed on Stripe's page, never on ours.
- [ ] **PR #150 (#79 part 2, Stripe payments; Tài; merged 26 Dec):** built and tried on Stripe's real test page on 25 Dec (paid, declined then paid,
  expired, Premium, webhook lost). Still open:
  1. Done 25 Dec in contract lock 2 (PR #116): 7b and 7i describe the built payment (CP asks Stripe itself when the webhook is
     lost; a repeated key of a failed payment answers 201 with `FAILED` and no page), and Internal has the same resend
     rule as External. `checkoutUrl` can be `null` in the `POST /payments` answer; the payment page handles it (#133, Done).
  2. Small, only if we see it: the clean-up job takes the 50 oldest overdue payments each minute, so 50 that fail every time
     would hold up newer ones (for example after changing to another Stripe account).
  3. The test cards also go into the demo script (item above).
- **Note for #87 and the demo (CP-REG-M02, from the SRS):** emails may only use letters, digits, `-` and `_` before
  the `@`, so `john.doe@…` is refused at registration. Use underscores in demo accounts; the #87 form must use the same
  pattern.
- [x] **Minh (Sprint 4, review module; done in #99):** the review shards are opened from the `review_shard` table, not
  `application.yml` (BE-M07).

## Diagram updates (Tài)

**Drawn 25 Dec, on `dev` since 27 Dec.** `docs/diagram/` now has two folders: `m1_diagram/` (everything as submitted for
Milestone 1) and `m2_diagram/` (the updated set: 8 sheets, 6 feature traces, the write-ups and the data dictionary; start
at its `README.md`). The design changes that waited here are drawn:

- [x] **ERDs:** `review_shard` and `review_bucket_map` with their lines, `notification.published_at`, the four Premium
  columns; every table compared with the migrations on `dev`. Since 27 Dec also `event_favorite.claimed_until` and
  `review_locator.created_at`.
- [x] **BE container:** RustFS instead of MinIO; new PNGs for the traces.
- [x] **FE component diagrams:** Tailwind CSS labels, `PaymentCheckout`, the six stores, `shared/hooks`, `ErrorBox`.
- [x] **BE diagrams:** `SearchApi`, `AccountApi`, `EventApi`; the live booking notification path.

Still to do:

- [x] **Tài, done 27 Dec:** `m1_diagram/` is the submitted version (only its links are new). What #70, #156, #163 and #177 had changed in the old
  documents is in the `m2_diagram/` copies.
- [x] **Tài, done 27 Dec, Milestone 2 dictionary:** `created_at` and its index on `review_locator` (from #99), the names of the identity checks (from #156).
- [ ] **Tài, before the final submission (card #207):** the labels of the two data models show 27 Dec, the write-ups 28 Dec. The container and component sheets and the six
  traces with their PNGs still show 25 Dec; many of their amber and grey boxes are on `dev` now (how: `m2_diagram/README.md` §5). Also on the sheets: messages to
  the Provider Portal are saved in `kafka_request`, not `core_outbox`; the review check goes to `ReviewEligibilityService`; cancelling is `CancelService`; the
  Event module doesn't read the membership store.
- [ ] **Everyone with an open PR that changes a table:** the dictionary to edit is `docs/diagram/m2_diagram/ERD docs/CP-data-dictionary.md`, never the
  `m1_diagram/` copy (#152 and #154 follow this since 28 Dec).
- [x] **Tài and Minh (#99), settled 25 Dec: `BookingPaymentApi.checkReviewEligibility`, in PR #154 and #99.** One name for the review check: `docs/plans/backend/33-payment-port.md` puts it in
  `BookingPaymentApi`, draft PR #99 calls it `BookingEligibilityApi`. The sheets use `BookingPaymentApi`.

## Sprint housekeeping

- [ ] **Boxes on the Sprint 2 cards in Done (Tài, 26 Dec):** ticked from the PRs, reviews and board history. Thirteen are complete (#25 has its README steps since 28 Dec). Three still have
  one open point, and a Done card with open boxes counts as invalid (under 10% allowed):
  - **#31:** Minh's two CI points (see Code notes).
  - **#35:** moved from Staging to Done without the Deployment stage, and without the "not applicable" note.
  - **#36:** moved from In Progress to Staging without a last stop in Review.
- [ ] **Stand-ups (Tài):** two records a week are required. There is one for 14 – 20 Dec (#8) and there are two for 21 – 27 Dec (#9 and
  #10). **28 Dec – 3 Jan needs two more**; upload each within 24 hours.
- [x] **Tài, board (done 28 Dec):** every card from Sprint Backlog on has its Target date and its Iteration, and #135 (S, 2 points) and #139
  (M, 3 points) have an estimate. Say so if you see it differently.
- [ ] **Everyone, cards in Staging (4 on 1 Jan):** #37, #87, #128 and #136. #117, #120, #125, #127, #129, #130, #137 and #161 went to Done on 1 Jan. #118, #119, #124, #126, #133 and #138 went to Done on 28 Dec, #134 and #145 on 30 Dec. All other Sprint 3 cards are Done.
  Each needs its Docker evidence and ticked boxes before Done: Done with open boxes counts as invalid (TW-U02).
  **Docker evidence:** none yet on #136 (after #132). #87 has its own and waits for PR #197. #128 has [real Google sign-in evidence](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/128#issuecomment-8156962837) on local Docker. #37 still needs the last answers from Team 11.
- [x] **`dev` → `main`, Sprints 2 and 3 (done 28 Dec, [PR #186](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/186)):** Nhật Anh opened it, Tài approved and merged it, and `main` is back in `dev`.
- [x] **Sprint 5 plan, agreed 29 Dec (`docs/meeting-minutes/sprint planning #5 (28-12).md`):** Minh and Nhật Anh agree with it, Edward's three points are answered in it. The eight new cards are on the board: #203 backend check (Minh), #204 and #205 UX checks (Nhật Anh, Minh), #206 demo script (Nhật Anh),
  #207 and #208 final design files (Tài, Nhật Anh), #209 and #210 submission files (Tài, Nhật Anh).
- [ ] **Tài, board:** the board's last iteration ends on Sat 2 Jan. Add the next one in the board's settings, then #209 and #210 get it; they have a target date, but no iteration yet.
- [ ] **Tài:** the day of the retro with the lecturer (week of 4 Jan).
- [ ] **`dev` → `main`, the rest of Sprint 4:** #152, #154, live notices (#171, #185), #195, #217 and the small ones #218 – #221 and #223 are in since 1 Jan; still missing are #192, and #197 if it is ready (#176, #183, #190, #191, #194, #196, #200 and Google sign-in, #100, are in since 28 Dec; #214, #215 and #216 since 30 Dec). A teammate opens it, Tài approves,
  nothing goes into `dev` in between, then `main` is merged back into `dev`. The text of #186 can be reused; correct its "Not in this release" list.
- [ ] **Tài:** the Sprint 2 and Sprint 4 review minutes (card #13; Sprint 3's are internal meeting #9). For Sprint 2: Review: what was merged in Sprint 2, what wasn't and why (late
  PRs, two review rounds on most plans, approvals reset by pushes). Retro: keep (PR reviews together, team notes, the
  package rule); change (open PRs earlier, approve instead of only commenting when there is no blocker, small PRs).
  Stand-up minutes go on card #2. Save in `docs/meeting-minutes/`.
- [ ] **Tài:** remove the local work folders of merged PRs (`git worktree remove`); the list is in [Who does what now](#who-does-what-now).
- [ ] **After the sprint:** delete merged branches, including `Tai-review-docs`.

---

## Done

_Newest first. Full wording of the old notes is in the git history before 16 Dec._

- **1 Jan — booking outcomes, cancelling and money back (#120, PR #152), reviewed stays (#127, PR #154) and live notices in the browser (#130, PRs #171 and #185)** merged, all approved by Minh. With them #217 (Team 11's 20 cities, approved by
  Edward), #221 and #219 (approved by Nhật Anh), #220, #223 and #218 (approved by Tài). Before the merge all of them ran together, with #195: 1,331 backend, 773 frontend and 64 fake Provider Portal tests pass. Admin bypass for #154 and #185 only: GitHub
  dropped Minh's approval by itself when the PR before it was merged (reason on the PRs).
- **1 Jan — full Docker check on `dev` (`344da505`), eight cards Done:** [#117](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/117#issuecomment-8278506383), [#120](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/120#issuecomment-8278506396), [#125](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/125#issuecomment-8278506552), [#127](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/127#issuecomment-8278503790), [#129](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/129#issuecomment-8278508466), [#130](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/130#issuecomment-8278508617), [#137](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/137#issuecomment-8278508630) and [#161](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/161#issuecomment-8278510529). Our own Kafka, the fake Provider Portal and empty databases, in Chrome at 1280
  and 390 px: a booking from search to the confirmed notice, cancelling with money back, a new review, live notices, and what happens when Team 11 or Kafka doesn't answer. Not with Team 11's own system: that is #139.
- **28 Dec — #145, phone calling codes and a UI review** merged (PRs #202 and #201, Edward; Tài approved both): 536 frontend tests on `dev`, checked in Chrome from 320 to 1280 px with test answers. The card stays in Staging until its Docker evidence is there.
- **28 Dec — release: Sprints 2 and 3 and the finished part of Sprint 4 are on `main`** ([PR #186](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/186), opened by Nhật Anh): 84 PRs since 12 Dec. Tài tried the same version in Docker and Chrome before
  approving: every service healthy, a search and a booking over Kafka with the fake Provider Portal, a payment with Stripe's test card, and the Premium account with its events.
  865 backend, 475 frontend and 64 fake Provider Portal tests pass. Not tried in that run: registering and the emails.
- **28 Dec — #145, My bookings in fixed columns** merged (PR #184, Edward): hotel, dates and rooms, status and buttons line up in every row from 1024 px; below that each booking stays a card.
  Nhật Anh approved it (475 tests with `dev`), Tài read the change. The card waits for its Docker evidence.
- **28 Dec — #118 and #119, the fake Provider Portal is complete** (PRs #181 and #182, Edward): it answers every request of CP and sends its own messages (outcomes, return payouts, rating
  requests, event suggestions), with resends, repeats and refusals on demand. Tài approved both and tried them in Docker with #152, #154 and #176. How to use it: `docs/setup/docker-guide.md`.
  Admin bypass: GitHub dropped the approvals by itself (reason on the PRs). Edward's Docker evidence is on [#118](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/118#issuecomment-8128489336) and [#119](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/119#issuecomment-8128489809).
- **27 Dec — cancellation status in My Bookings** merged (PR #172, Edward, card #79): "Cancellation requested" stays after a reload, a refusal by the hotel is shown, and there is a clear message when the
  hotel can't be reached. Tài approved it and pushed one fix: a refusal that came while the page was open didn't show (`6d3c124`, test `5d1d0e0`). Tried in Docker with #152 and the fake Provider Portal.
- **27 Dec — #124 notice when Premium ends** merged (PR #179, Edward): a job tells each customer once, in the inbox and by email. Tài approved it: 1,057 backend tests, and in Docker two
  backends shared 300 ended memberships with exactly one notice and one email each, also when one of them was stopped in the middle. Tài changed the time from once a day to every hour
  (`bfe3dab`): with one run at 00:05 UTC most customers would hear it a day late. Card → Staging (Docker evidence to add).
- **27 Dec — #118 fake Provider Portal, part A** merged (PR #180, Edward): cities, search, rooms and quotes over a local Kafka, without Team 11. Tài approved it: 28 tests, and
  search, orders, both Premium discounts and every failure mode tried in Docker with our real Kafka client. How to use it: `docs/setup/docker-guide.md`. Card #118 stays in Review for #181.
- **27 Dec — three PRs, tested together before the merge** (1,052 backend and 471 frontend tests):
  - **#136 event reminders** (PR #177, Nhật Anh; Edward approved it): two months before a saved event, the job claims the favourite and asks for a suggestion. Card → Staging.
  - **#145 events, notifications and reviews pages** (PR #174, Edward; Nhật Anh approved it): the last part of the new look. The card waits for its Docker evidence.
  - **#133 payment pages on the real backend** (PR #178, Edward; Nhật Anh approved it): paid, declined, expired and cancelled checked. Tài pushed Nhật Anh's four small points and approved
    the last version. Card → Staging; the evidence comes from the full setup with the Stripe test keys.
- **27 Dec — #126 ratings over Kafka** merged (PR #155, Minh): Team 11 can ask for one provider with comments, or for up to 50 at once. Tài approved it after two rounds;
  805 backend tests with `dev`. Admin bypass: GitHub dropped the approval by itself (reason on the PR). Card → Staging (Docker evidence to add).
- **27 Dec — seven PRs, all approved by Minh.** Tested together before the merge: 792 backend tests (one failure: the test that fails now and then, see
  [After the merges of 26 Dec](#after-the-merges-of-26-dec)) and 468 frontend tests.
  - **#88 notifications core** (PR #111, Nhật Anh): inbox, mark as read and emails, with the fix for the favourite race. Card → Staging.
  - **Contract lock 2** (PR #116) and **the clean-up** (PR #163, Tài). #163 with the admin bypass: `dev` had to go in first, with no change by hand (reason on the PR).
    Card #131 → In Progress until Team 11's last answers are in.
  - **#117 parts 2 and 3** (PRs #149 and #151, Tài): search, rooms, quotes and paid bookings over Kafka. #151 with the admin bypass: GitHub dropped the approval
    because #149 went in first (reason on the PR). Card #79 → Staging; card #117 stays in Review for #176.
  - **#161 one command for the full Docker stack** (PR #169, Tài). Card → Staging. **#170** (Tài): `"ok": null` in a request.
- **27 Dec — #102 module rules test** merged (PR #142, Nhật Anh): Minh approved it. Seven tests check the five rules of `docs/team-rules.md` §2 in every backend
  build; 578 backend tests together with #99 and #156. Card #102 → Staging (short Docker check to add).
- **27 Dec — #145 part 2, the provider page and the page effects** merged (PRs #165 and #166, Edward): Nhật Anh approved #165 and Tài #166; 468 frontend tests, tried on
  desktop and phone size. #165 with the admin bypass (reason on the PR). Card #145 stays in Review for Edward's last PR.
- **27 Dec — contract lock 1** merged (PR #70, Tài; Minh approved), and **Minh's tracker and Docker evidence update** (PR #160).
- **26 Dec — #137 reviews, events and notifications pages** merged (PR #162, Nhật Anh): Edward approved it, Tài read the pages and tried them on desktop and phone
  size; 465 frontend tests. Admin bypass after a small conflict in `BookingTable.jsx` (reason on the PR). Card #137 → Staging: Docker evidence to add, and the pages
  move from the mocks to the real backend once #111 and #125 are on `dev`.
- **26 Dec — #144 homepage and #145 part 1, the ivory and gold theme** merged (PRs #147 and #146, Edward): Nhật Anh approved both, and every point of Tài's lead
  checks is in; 465 frontend tests together with #162. #147 with the admin bypass (reason on the PR). Card #144 → Staging (Docker evidence to add); #145 stays in Review for #165 and #166.
- **26 Dec — four small follow-ups** merged: #153 (#83, Minh: an avatar upload stops after 5 s, and a storage problem gives 503), #157 (#81, Minh: fixed nginx version),
  #164 (#123, Edward: "$100" in the Premium page document) and #158 (#82, Minh; Tài approved it: there is no REST way in for booking outcomes any more, and only
  Stripe's exact webhook call skips the browser checks). 542 backend tests.
- **26 Dec — #79 part 2, Stripe payments** merged (PR #150, Tài): real test payments for bookings and Premium, the Stripe webhook, the clean-up jobs and
  labels on our payments, so that Team 11's are ignored. Minh approved the backend after three rounds, Edward the frontend use. Merged with the admin bypass
  after a small conflict (reason on the PR); 541 tests with `dev`. Card #79 stays in Review for #151.
- **26 Dec — #79 part 1, orders and My Bookings** merged (PR #114, Tài): Minh approved the backend after three rounds (388 tests with `dev`),
  Edward the frontend use. Card #79 stays in Review for #151.
- **26 Dec — #121 USD prices and Team 11's IDs in the partner stub** merged (PR #140, Tài): Minh compared the six rooms with the agreements note and approved
  it; merged with the admin bypass (reason on the PR); 452 tests with `dev`. Card #121 → Staging (Docker evidence to add).
- **26 Dec — #117 part 1, the Kafka setup** merged (PR #141, Tài): local broker, settings, message envelope and sender, off by default; Minh approved it
  after two rounds (353 tests). Card #117 stays in Review for #149 and #151. A real connection to Team 11 is still to be tried (#139).
- **25 Dec — #80 search backend** merged (PR #110, Nhật Anh): cities, search and provider rooms on the PP stub, with the limit of
  60 calls a minute; Minh approved after three rounds (291 tests with `dev`), Tài's lead check on 21 Dec. `SearchApi.timeZoneOf` is
  real now. Card #80 → Staging (Docker evidence to add, with the #89 pages). Next: `dev` into #114, then #140.
- **25 Dec — #123 USD prices on the payment and Premium pages** merged (PR #148, Edward): Nhật Anh checked the pages and
  the numbers. Card #123 → Staging (Docker evidence to add). The PP stub stays on the old prices until #140.
- **24 Dec — #122 USD prices and four amenities: seed and search pages** merged (PR #143, Nhật Anh): Edward checked the
  numbers and the pages, Tài the IDs, prices and totals against Team 11's list; 266 backend tests with #141 and #142.
  Card #122 → Staging (Docker evidence to add). The payment mocks followed with #123 (25 Dec); the PP stub stays AUD until #140.
- **24 Dec — #83 profile and avatar backend** merged (PR #97, Minh): Tài reviewed the backend, Edward the frontend side;
  234 tests with `dev`. Card #83 → Staging (Docker evidence to add). Next: the profile page on the real backend (#87).
- **24 Dec — #85 events, favourites and admin events** merged (PR #113, Edward): Tài synced it with `dev` (GitHub kept
  dismissing approvals on the old merge base) and re-approved, Nhật Anh approved; 235 tests. `DevEventStub` is gone, so
  `EventApi` is real. Card #85 → Staging (Docker evidence to add). Next: Nhật Anh syncs #111.
- **24 Dec — #38 Kafka hosting plan** merged (PR #98, Minh): Team 11's answers are in it (their broker, LAN, SCRAM login,
  seven topics, groups, retries) with the joint test checklist; Tài's lead review checked it against contract lock 2,
  PR #66 and the questions file. Card #38 → Staging. Left over: the rules and #66 alignment above, and the joint test.
- **23 Dec — #84 Premium subscriptions** merged (PR #112, Edward): Tài's review (two rounds; 217 tests merged with
  `dev`): per-customer lock in `activate`, `DevPremiumStub` removed, purchase-key and two-tab tests. Card #84 → Staging
  (Docker evidence to add). **#87 follow-up** merged (PR #115, Edward): register, activate and refresh keep their
  state on `429 AUTH_RATE_LIMITED` with the `Retry-After` countdown; Tài's lead check (279 tests with `dev`), Nhật Anh
  approved. Card #87 stays in Staging.
- **23 Dec — #82 account + security** merged (PR #96, Minh): Tài's backend + security review (two rounds; 199 tests
  merged with `dev`), Edward's frontend-side approval (cookie, CSRF and both 503s fit #108; `429 AUTH_RATE_LIMITED` is
  handled in #115). Brings the real `AccountApi.emailOf` (unblocks #88 / #111) and Spring Security for every endpoint.
  Card #82 → Staging (Docker evidence to add). Next: Minh takes #97 (#83) off draft; Nhật Anh syncs #111.
- **22 Dec — #87 account pages and #86 payment and Premium pages** merged (PR #108, then PR #109, Edward): Nhật Anh
  reviewed both (the CSRF refresh retry on #108 and the session reset of the Premium purchase on #109 were fixed
  before his approval); Tài's lead checks 21 Dec. GitHub showed a false conflict on #109 after #108 merged, so Tài
  merged `dev` in (276 tests, lint, build pass) and re-approved as merger. `premiumPurchaseStore` and the "unknown"
  result are in `payment-premium-pages.md` §2.4. Cards #86 and #87 → Staging; Docker evidence still to add. The
  Sprint 4 test points from both reviews stay in Code notes.
- **21 Dec — #30 seed loader** merged (PR #107, Nhật Anh): Tài's review asked for one fix: countries, currencies and
  cities moved from the seed into the migration `V202612181500__reference_data.sql`, so every profile has them. Re-check:
  172 tests pass merged with `dev`; the password hashes and activation token match #96. GitHub showed a false conflict
  (the branch had copies of the #103 and #105 commits), so Tài merged `dev` into the branch and re-approved. The seed
  loads only in `dev`. Card #30 → Staging. **#29 closes too:** a #107 test proves the dev user is the seeded A1, so no
  follow-up PR is needed.
- **21 Dec — #75 and #77 migrations** merged (PR #103, Tài): Minh approved the #75 files (126 tests, the 18 tables
  compared with the dictionary on an empty PostgreSQL 17), Nhật Anh reviewed the #77 files (no blockers). Cards #75 and
  #77 → Staging. Follow-ups for #79, #85 and the dictionary are in Code notes.
- **21 Dec — #74 notification, push and email interfaces** merged (PR #104, Nhật Anh): Tài's lead check, Minh approved
  (88 tests). Card #74 → Staging. Unblocks #96 and #97.
- **21 Dec — #78 notification tables** merged (PR #105, Nhật Anh): Tài's lead check, Minh approved (150 tests; the same
  notice inserted twice leaves one row per channel). Card #78 → Staging. Sprint 3 migrations are complete.

- **21 Dec — #81 backend and frontend Dockerfiles** merged (PR #95, Minh): Tài's lead check and Edward's review both ran
  the whole stack in Compose. Card #81 → Staging. The nginx pin moves to Sprint 4 (Open design PRs).
- **21 Dec — #72 `BookingPaymentApi`, `SearchApi` and the partner (PP) stub** merged (PR #93, Tài): Edward's 4 points
  fixed, then approved (80 tests pass). Card #72 → Staging. Unblocks #79, #80 and #84.
- **21 Dec — #89 search, booking and My Bookings pages** merged (PR #94, Nhật Anh): Tài's lead check and Edward's review
  (208 tests, lint, build). Card #89 → Staging; Deployment in Sprint 4 after #80.
- **21 Dec — #46 mock fixes** merged (PR #106, Nhật Anh; Edward approved): ongoing events show again, event notices are
  hidden without Premium, and the #46 plan uses `notificationStore` / `membershipStore`.

- **20 Dec — #71 `AccountApi` with the dev email stub** merged (PR #90): Tài reviewed and approved (55 tests pass with
  `dev`); the real `emailOf` must land before #88 (Code notes).
- **20 Dec — #76 account and customer tables** merged (PR #91, `V202612171612__account_identity`): Tài reviewed and
  approved (columns match the dictionary §4, seed A1 – A8 fit, 53 tests pass); 5 small points moved to Sprint 4 (Code
  notes). Unblocks #75, #77, #78, #30, #82 and #83.
- **20 Dec — Module rules are enforced by a test** (Nhật Anh's findings, 19 Dec): ArchUnit check, card #102 for
  Sprint 4; repositories stay in `repository/`; rules in `docs/team-rules.md` §2.
- **19 Dec — #44 account pages and layout plan** merged (PR #56): Tài's lead review (7 points, all answered), Nhật Anh
  approved. Tài merged `dev` in to fix one conflict in `mocks/handlers.js`. **For everyone using mocks:** only the fake
  accounts work now, password `Str0ng!pass` (`liv.parker@example.com`, `locked@…`, …; list in
  `docs/plans/frontend/account-pages-layout.md` §6). Card #44 waits in Staging for Deployment evidence (Docker, #81).
- **18 Dec — #73 `PremiumApi` and `EventApi` with dev stubs** merged (PR #92): Tài reviewed and approved; the 4 small
  points go to #84. PR #93 (#72) now targets `dev`. Card #73 waits in Staging for Deployment evidence (Docker, #81).
- **18 Dec — #45 search, booking and My Bookings plan** merged (PR #61): Edward re-reviewed and approved on 16 Dec; the plan,
  the mocks and the first version of the pages are on `dev`. The §8 changes are card #89. Card #45 waits in Staging for
  Deployment evidence (Docker, #81).
- **16 Dec — #43 payment and Premium pages plan** merged (PR #55): Nhật Anh reviewed, fixed three points and approved; card
  moved to Done. Its pages are card #86. **Edward:** `git pull` if you go back to that branch.
- **16 Dec — Progress tracker by module** created (`docs/M2-progress-tracker.md`); rules moved to `docs/team-rules.md`.
- **16 Dec — Sprint 3 plan adopted:** cards #71 – #89 created, load rebalanced (15 / 15 / 14 / 14 points), gap check done.
- **15 – 16 Dec — Sprint 2 reviews and merges:** #49, #50, #51, #52, #57, #59, #60, #62, #63, #64, #65, #67, #68 and #69
  merged; the planned renames in #57 and #62 (module `eventnotification`, `web/` → `controller/`) and the push-eligibility
  question on #62 are done; card #31's reviewer mismatch is recorded in the contribution tracker (⚠ note).
- **15 Dec — Naming audit against M1:** `ErrorBox`, `profileStore` as the fifth store, `shared/ui` only for shared parts,
  `GoogleButton` in Auth, `SearchApi` and `AccountApi` on the interface list, `ReminderScheduler`, `dedupe_key`,
  `premium_subscription` payment fields: all written into the PRs and now in the rules file.
- **15 Dec — Backend package rule:** #63 skeleton renamed and given `api/` + `CountryInternalApi`; card #26 updated.
- **15 Dec — #33** payment API designed and merged (PR #65); card renamed to `BookingPaymentApi.paySubscription` on 16 Dec.
- **15 Dec — #39** fake PP plan merged (PR #68); its test data agrees with the #32 seed plan (B1 – B13 checked). The
  responder itself is built in Sprint 4.
- **14 – 15 Dec — Contract sync (PR #59, Minh):** shared error codes, `502 PAYMENT_GATEWAY_UNAVAILABLE`,
  `GET /events/favorites`, `404 EVENT_NOT_FOUND`, last paid period kept after expiry, comment paging fields, refresh cookie
  and CSRF, the three Premium columns in the data dictionary.
- **15 Dec — Sprint 2 table** in `docs/M2-contribution-tracker.md` updated from the PRs; #25, #27, #31, #36 moved to Done.
- **13 Dec — Guests can search without signing in** (now in the rules file, §4).
- **12 Dec — Tailwind CSS** set up in the frontend (PR #47, Edward); styling rules in the frontend README.
- **11 Dec — "File name too long" when pulling:** the long diagram and trace file names were shortened (commit
  `54d9303`). Just `git pull`; no Git setting needed.
- **Earlier — local clean-up:** work folders `RSCP-26`, `-28`, `-29` removed after their PRs merged.
