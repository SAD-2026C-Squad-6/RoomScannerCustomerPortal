# Team notes

What still has to happen, and who waits for whom. What we always **follow** is in [`team-rules.md`](team-rules.md). Everything that was
finished in December, with all review details, is in the [archive](archive/team-notes-december.md).

**How to use this file**
- **Start at your name in part 1.** The last column says where the details are.
- **New point:** add it to its part with who, what and why (card, PR or document). If it is real work, also make a card.
- **Keep it short:** at most about five lines. The details of a review stay on the PR; link to it.
- **Done:** delete the point and write one line in part 8. At the end of the sprint, part 8 goes to the archive.
- A rule or decision that stays true goes into `team-rules.md`, not here.

**Last updated:** 2 Jan 2027

**Dates:** headless components merged **Sat 2 Jan** · own work done **Mon 4 Jan** · code freeze **Wed 6 Jan** · lab test **Fri 8 Jan** · submission and
interview **Wed 13 Jan, 18:00**

| Part | What is in it |
|---|---|
| [1. Who does what now](#1-who-does-what-now) | Each person's list, in order |
| [2. Team 11 and the joint test](#2-team-11-and-the-joint-test) | Answers we wait for, the connection, test data |
| [3. Open PRs and code](#3-open-prs-and-code) | PRs to fix or review, small code points, decisions |
| [4. UX checks](#4-ux-checks) | Findings and who fixes them |
| [5. Design files and documents](#5-design-files-and-documents) | Diagrams, files for the archive, documents to tidy up |
| [6. Board, minutes and release](#6-board-minutes-and-release) | Cards in Staging, meetings, `dev` → `main` |
| [7. Good to know](#7-good-to-know) | For testing and the demo, and limits we accept |
| [8. Done](#8-done) | This sprint only |

---

## 1. Who does what now

| Who | What, in this order | By | Part |
|---|---|---|---|
| **Ngọc Tài** | 1. Send Team 11 the short list (part 10) and agree a new day for the joint test | now | [2](#2-team-11-and-the-joint-test) |
| | 2. Merge #224 (catalogue), #225 (fits Team 11's code), #227 (the guest's name) and #229 (the city of the order), after the reviews | 2 Jan | [3](#3-open-prs-and-code) |
| | 3. Design files, backend (#207): merge PR #230 after Minh's last look | 4 Jan | [5](#5-design-files-and-documents) |
| | 4. Minutes (#13), two stand-up records (#2), the next iteration on the board, the day of the retro | 4 Jan | [6](#6-board-minutes-and-release) |
| | 5. Tidy up the long documents, one at a time | – | [5](#5-design-files-and-documents) |
| **Kiếm Minh** | 1. Look at PR #230 once more, after the two corrections | 4 Jan | [5](#5-design-files-and-documents) |
| | 2. Last pass of UX check 2 (#205), possible now that #135 is merged | 4 Jan | [4](#4-ux-checks) |
| | 3. With Edward: confirm the joint browser check of the Google sign-in (#128) | 4 Jan | [6](#6-board-minutes-and-release) |
| | 4. With Tài: the joint test (#139) and the minutes (#13) | new day | [2](#2-team-11-and-the-joint-test) |
| **Edward** | 1. Review #224, #225 and the backend of #227 and #229, in this order; #222 (UX check 1, docs only) | 2 Jan | [3](#3-open-prs-and-code) |
| | 2. Docker evidence for the headless components (#135), the event notices (#132) and the account pages (#87) | 4 Jan | [6](#6-board-minutes-and-release) |
| | 3. The 11 findings of UX check 1, number 1 first | 4 Jan | [4](#4-ux-checks) |
| | 4. Small: the two CI points, the missing tests | 4 Jan | [3](#3-open-prs-and-code) |
| **Nhật Anh** | 1. Design files, frontend (#208): the headless components, in a second PR | 4 Jan | [5](#5-design-files-and-documents) |
| | 2. Demo script (#206), with the Stripe test cards | 4 Jan | [7](#7-good-to-know) |
| | 3. UX check 1 (#204): PR #222, and once more now that #135 is merged | 4 Jan | [4](#4-ux-checks) |
| | 4. Docker evidence for the event reminder (#136), possible now that #192 is merged | 4 Jan | [6](#6-board-minutes-and-release) |
| **Everyone** | Keep your own cells in the two trackers up to date when your card moves | – | [rules](team-rules.md) |

---

## 2. Team 11 and the joint test

Everything we agreed with Team 11, and **everything we still need from them, is in one file: [`team11-agreements.md`](team11-agreements.md#10-still-open)**
(part 10 is the open list). New questions and reminders for them go there. This part is only what **we** have to do.

- **Tài, send part 10 as one message** (#131). Since 2 Jan it only has what their code can't tell us: five points to answer or send, three to build, and the checks before the
  test. What their code already answers is in part 11.
- **Their contract** (#131): the one in SharedDocumentation is v2.1 of 3 Dec, and their code is newer. So we compare with their public code, by reading; nothing of it was run.
  Look again before the joint test, above all when the quote and the booking are connected.
- **After each answer of theirs:** change the contract in both repositories and write both commits on #131. Our version is final since 1 Jan (`3c3851a3` here,
  `40f9a56` in SharedDocumentation); no field is open any more; what they still have to build is in [one table](api-contract/Team12_API_Contract_External.md#open-points).
- **Tài, "Waiting to be merged" for Team 11:** the External contract in SharedDocumentation starts with the seven changes that touch them (only there, not in our copy).
  After a merge, take its rows off: #224 = 5 and 6, #225 = 1 (`providerId`), 2, 3 and 4, #227 = 1 (`guestName`), #229 = 7.
- **Tài and Minh, a new day for the joint test** (#139). It was planned for Thu 31 Dec and hasn't taken place: Team 11's code isn't finished, they are
  busy with another course, and they ask to do it after the exams. Tài arranges the day with them directly, so it isn't in part 10. Steps: [`139-joint-test.md`](setup/139-joint-test.md), APIs: [`139-api-test-list.md`](setup/139-api-test-list.md). **Possible now:** connection, cities, search,
  room list, ratings, event suggestions (with #192) and the review check.
  **Not yet:** a whole booking, because their quote and booking answers aren't connected on any branch (2 Jan).
- **Tài, before that day:**
  - Their Tailscale network is joined. From inside our backend container, check that the broker's address works and that the broker gives the same address back
    (rows 1 and 2 of §10 in [`37-kafka-topics-freeze.md`](plans/infra/37-kafka-topics-freeze.md)).
  - Put their login into `infra/.env`, try it, and add the commands for `test.cp-pp` to `139-joint-test.md`, part 2, step 3. If they switch to TLS, mount their
    certificate; a real `SASL_SSL` connection was never tried.
  - Payments: `STRIPE_WEBHOOK_SECRET` is still missing in `infra/.env`. When their Stripe test key comes, set up the returns account through their link and tell them
    when it can receive transfers. Pay with `4000 0000 0000 0077`, and first check that one payment and its return both show USD.
- **When their booking numbers come (Tài, Nhật Anh):** write a small script that changes them in the loaded data, in the core database and on both review shards
  together (`review_locator.booking_ref` points at the booking). Don't change the seed files: a new load shifts all dates. Without the numbers, cancelling
  and reviewing the 42 test bookings can't be tested.
- **Where their code and ours didn't fit** (read on 1 and 2 Jan: their `dev` up to `46c21582` and the open branches). The last column says what they still have to do:

  | Problem | Our side | Their side |
  |---|---|---|
  | Their booking answers `INTERNAL` for a fault of its own, which isn't in the contract | We send the same message again, like after no answer (#225) | Nothing |
  | The quote says `SOLD_OUT`, the contract `INSUFFICIENT_AVAILABILITY` | We understand both (#225) | Nothing |
  | A paid booking needs the `providerId` | We send it now (#225) | Use it when `booking.create` is connected |
  | Their ratings page hides options without `starGroup` ([Minh](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/131#issuecomment-8278713972)) | We send it now (#225) | Nothing |
  | A room without a price is sent with `null` | We leave it out (#224) | Nothing |
  | Their booking table needs the guest's name | The booking form asks for it, and we send `guestName` (#227) | Use it when `booking.create` is connected |
  | A quote expires by the time we sent the order, not by `paidAt` | Nothing to do, we send `paidAt` | Compare with `paidAt`, in part 10 |
  | Their saved quote has no `version` of the discount package, and we refuse a discount without it | Nothing to do | Send `discountPolicy` with `packageId` and `version`, in part 10 |
  | The quote has no names and no pictures | We read them from their search and room list (#176), first in the customer's city (#229) | Nothing |
  | They expect us to offer only rooms that fit the guests | We only check rooms against guests, as their quote does | Nothing |
  | Pictures are paths on their machine without Cloudinary | – | In the check list of part 10 |
  | Returning money: since 2 Jan their `dev` sends `payout.status.record`, also for a refused order, and the fields, the reasons and the order of the versions fit the contract | Nothing | Their Stripe key and our returns account, in part 10. Until then every return stays `PENDING` |
  | Quote and booking requests aren't connected on any branch | – | The day, in part 10 |
- **Decide (Tài, Edward), the rating on the result cards:** Team 11 sends none in the search, because the ratings are ours, so every card says "no ratings yet" against their
  system. Proposal: our backend fills it in from our own reviews.
- **Decide (Tài, Minh), the SRS's redundant rating service:** the interface table says that rating requests go on through a second service when the first one fails. No card has it.

---

## 3. Open PRs and code

**Pull requests**

- **#222, UX check 1 (Nhật Anh, #204):** Edward reviews it.
- **#224, catalogue (Tài, #139):** a room without a price or a city that the database refuses no longer stops the whole answer. Edward reviews it.
- **#225, fits Team 11's code (Tài, #139):** the four points of the table in part 2. Edward reviews it. After #224 or this one, the other may need `dev` merged in.
- **#227, the guest's name (Tài, #139):** a new field in the booking form, a new column `booking_order.guest_name`, and `guestName` in `booking.create`. It contains #225, so
  #225 goes first. Edward reviews the backend. Nhật Anh checked the form (2 Jan): fine. Optional, not in the PR: the typed name is empty again after signing in, or after coming
  back from the payment page.
- **#229, the city of the order (Tài, #139):** the room page sends the city of the search, so the backend finds the names of the hotel and the room with 2 questions to Team 11
  instead of up to 11. It contains #227. Edward reviews the backend; Nhật Anh checked the frontend (2 Jan): fine.
- **#230, design files, backend (Tài, #207):** three sheets, three traces, two data models and the write-ups. [Minh's two corrections](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/230#pullrequestreview-6588556395)
  (cancelling by the customer, and ratings on two shards) are made; Minh looks once more. What is left: part 5.

**Code still to do**

- **Tài, small clean-up PR:** old plan paths (`docs/backend/…` instead of `docs/plans/backend/…`) in 13 Java files, `infra/docker-compose.yml` and the fake Provider Portal; and more time for
  `KafkaPartnerClientTest.anAnswerThatComesAfterTheCustomerLeftClosesTheRequest`, which failed once on a busy machine.
- **#203, backend check:** Minh's [full Docker run of 1 Jan](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/203#issuecomment-8279925196) passed and is reviewed. The event
  suggestions [passed too](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/203#issuecomment-8300587046) (2 Jan: six cases, also a lost and a repeated answer) and are reviewed. Minh moves the card on.
- **Edward (#31), two points on the CI:** after a `dev` → `main` merge the run on `main` skips all test jobs (set `base: ${{ github.ref }}`); and a missing `package.json` or `mvnw`
  skips its job instead of failing it.
- **Edward, tests that are still missing** (#87, #86): `useAvatarUpload` with the file name, `useRegister`, a signed-in customer who opens `/login`, and a second customer on the
  payment page in the same tab. Also a comment that cookies and CSRF only work while `VITE_API_BASE_URL` is the same-origin `/api`.
- **Edward, small:** the fake Provider Portal answers `NOT_FOUND` for an unknown city, Team 11 an empty list. No effect on us.
- **Edward and Tài, searching for a hotel by name** ([Minh, #203](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/203#issuecomment-8279925196)): our fake Provider Portal and our stub only know room types, amenities and provider types in
  the typed text, as the contract says, so "river" doesn't put Saigon River first. Team 11 also scores names (Minh read their query). In the joint test (#139), try a name and a second page; then decide
  whether the contract and the fake get it too.

**Decisions (Tài)**

- A card was declined and the page then ran out: the order keeps `card_declined: insufficient_funds` instead of `checkout_expired`. The customer sees the real reason either
  way. Proposal: keep it.
- May an unpaid Premium purchase have `starts_at` without `ends_at`? The table and the dictionary both allow it today (PR #103).

**Only if time is left**

- Very large guest counts give the wrong 400, because adults + children is added up as `int` (`OrderService`).
- `BookingReviewReadApi` becomes required once reviews run in every profile (today only with `reviews`).
- The night theme (#145), and a status column of about 15rem in My bookings, so that "Waiting for receptionist approval" fits on one line.

---

## 4. UX checks

- **UX check 1 (#204, Nhật Anh):** [12 findings](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/204#issuecomment-8272255319), number 11 is fixed (PR #223), the other 11 are with Edward. Most important: pressing Enter twice on
  **Cancel event** cancels the event for good.
- **UX check 2 (#205, Minh):** [retest of 1 Jan](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/205#issuecomment-8279927272): loading, errors, ratings and live notices are fine at both sizes. Still to do after #135: the three
  dialogs, one complete pass with the keyboard, a real screen reader, and the last screenshots. The list is in [`ux-checks.md`](ui-ux/ux-checks.md).
- **Three dialogs (Edward with #135, Nhật Anh):** in All reviews, booking details and Delete review, Tab leaves the dialog, and after closing, the focus doesn't go back to the
  button that opened it. The shared dialog (PR #226, merged on 2 Jan) fixes all three; Minh tries them again in #205.
- **Headless components (#135, Edward):** merged on 2 Jan (PR #226), in time for the frontend Ultimo point (FE-U01). Left: the Docker evidence on the card.

---

## 5. Design files and documents

- **Design files, backend (#207, Tài), PR #230:**
  - The three sheets, three traces, two data models and the write-ups match the code of 2 Jan, and [Minh's five points](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/207#issuecomment-8251949461) are in. Minh compares it once more.
  - More updates follow when a later change touches the sheets: redraw what changed, and take the "On dev" labels off.
- **Design files, frontend (#208, Nhật Anh):** the three sheets and three traces match the code of 2 Jan (PR #228, merged). Left: the headless components on the sheets, in a second PR. Edward reviews it.
- **Interview questions (Tài, before 13 Jan):** part 4 of [`M2-contribution-tracker.md`](M2-contribution-tracker.md#4-interview-prep-be-ready-to-explain) only has the cards of Sprint 2. Add those from Sprint 3 on.
- **Contribution sheet (#209, Tài):** copy the tables of the tracker **without the extra reviews**. "Review" there is only the reviewer of the sprint planning.
- **For the archive later (Tài):** `team11-test-bookings.md` after the joint test; `docs/diagram/m1_diagram/` can go now (many documents link to it).

**Documents to tidy up (Tài), one at a time, in this order.** Nothing is deleted: old text goes to `docs/archive/`.

1. The joint test is described four times: `139-joint-test.md`, `139-api-test-list.md`, part 6 of the hosting plan (#38) and part 10 of the topics page (#37). One sheet for the day. With Minh.
2. Four design plans of mid-December (17,500 together: #36, #40, #41, #42), written as proposals, but all built. A short "how it works now" for each. With Minh.
3. How to run the project: `README.md`, `backend/README.md`, `docker-guide.md` and `full-stack.md` explain partly the same. One start page.
4. Finished build plans (`79-pr2`, `117-pr3`, `120`, `127`, part 9 of the fake Provider Portal plan): to the archive after the code freeze, because comments in the code name them.
5. [`CP-PP-Agreement.md`](api-contract/CP-PP-Agreement.md) (4,600): after the submission, because it is part of the final contract.

---

## 6. Board, minutes and release

- **Cards in Staging (6).** Each needs its Docker evidence and all boxes ticked before Done (TW-U02):
  - **#37:** Tài, waits for Team 11's last answers.
  - **#87 and #135:** Edward. #197 and #226 are merged, so both can be shown in one run.
  - **#128:** Minh and Edward confirm the joint browser check. Minh's own run is [on the card](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/128#issuecomment-8156962837).
  - **#132 and #136:** Edward and Nhật Anh. [Minh's Docker run of 2 Jan](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/203#issuecomment-8300587046) shows a due reminder, the request to the fake Provider Portal and the notice. Link it on
    both cards, and add what is still missing.
- **Three Done cards have one open box each** (a Done card with an open box counts as invalid, under 10% is allowed): #31 (the two CI points above), #35 (skipped Deployment), #36 (skipped
  the last stop in Review).
- **One real activation email** should arrive in Mailtrap once (card #82). So far only a booking and a Premium email were tried.
- **Release `dev` → `main` for the rest of Sprint 4:** everything is in, also #197. A teammate opens the PR, Tài approves, nothing goes into `dev` in between, then `main` is
  merged back. The text of [#186](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/186) can be reused; correct its "Not in this release" list.
- **Minutes (#13, Tài and Minh):** the reviews of Sprint 2 and Sprint 4 are missing, with their real dates and who was there ([Minh's input](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/13#issuecomment-8251956674)). Ideas for Sprint 2: late PRs, two review
  rounds on most plans, approvals lost by pushes; keep reviewing together and these notes; open PRs earlier and keep them small.
- **Stand-ups (#2, Tài):** Thu 31 Dec is written (meeting #11). Sun 3 Jan (meeting #12) is prepared as a draft on Tài's machine: finish it after the
  meeting, commit it the same day, and link it on the card. Then one more between 4 and 6 Jan.
- **Board (Tài):** the last iteration ends on Sat 2 Jan. Add the next one in the board's settings, then give it to #209 and #210.
- **Retro with the lecturer (Tài):** agree the day, in the week of 4 Jan.
- **After the sprint (Tài):** delete merged branches, also `Tai-review-docs`, and remove the local work folders of merged PRs (`git worktree remove`).

---

## 7. Good to know

**For testing and the demo**

- **Start with empty databases** before the demo and before a run used as evidence: `docker compose down -v`, then start again. The test data counts its dates from the day
  it is loaded. **Never do this with the project `rscp-joint`** on Tài's machine: it holds the data for the joint test, loaded on 29 Dec.
- **Stripe test cards** (also for the demo script, #206; check them on Stripe's "Testing" page). The card is typed on Stripe's page, never on ours:

  | Card | What happens |
  |---|---|
  | `4242 4242 4242 4242` | succeeds |
  | `4000 0000 0000 0077` | succeeds, and the money is available at once (needed to show a return) |
  | `4000 0000 0000 9995` | declined, insufficient funds (the "exact cause" in the demo) |
  | `4000 0000 0000 0069` | declined, expired card |
  | `4000 0000 0000 0127` | declined, wrong CVC |
  | `4000 0000 0000 0002` | declined without a reason |

- **Demo accounts:** before the `@`, an email may only have letters, digits, `-` and `_` (CP-REG-M02), so `john.doe@…` is refused. Use an underscore.
- **Don't reload pages too often in the demo.** Each reload checks the session, at most 20 times a minute, and in Docker all browsers count as one address. After that the login page
  counts down for up to a minute.
- **Mailtrap's free plan** takes about one email every 10 seconds. Several at once are sent again later, so wait before you report a missing one.
- **Local database from before 27 Dec:** look for paid orders that were never sent before you update ([how](plans/backend/117-pr3-booking-command-plan.md)).
- **A Kafka test fails once with "Text file busy":** a timing problem in the test library. Run it again.

**Limits we know and accept**

- A city that Team 11 adds while our backend runs shows up after our next restart.
- Team 11's quote has no names, so every order costs two more questions: a search in the customer's city, and the room list. If the room isn't in that city, we search the others one
  by one, and stop after 5 seconds (#229).
- An answer that comes after the hour of resends while our database is down is lost. The order is already marked `UNKNOWN`, and the backend README shows how to send the message again.
- With the partner stub instead of Kafka, a stop between saving the payment and the stub's answer leaves the order waiting for good. The joint test and the demo use Kafka.
- The clean-up job takes the 50 oldest overdue payments each minute, so 50 that fail every time would hold up newer ones.

---

## 8. Done

_This sprint, newest first. Everything before 1 Jan is in the [archive](archive/team-notes-december.md)._

- **2 Jan, three PRs merged:** the headless components (#226), the profile after a lost save (#197) and the frontend design files (#228). Tested together before the merge: 809 frontend tests.
- **1 Jan, event notices over Kafka (#192) merged:** a due favourite asks Team 11 for places to stay, and the answer becomes a notice. Tested with `dev`: 1,341 backend tests.
- **1 Jan, shorter documents:** these notes, the contribution tracker and the progress tracker. The old versions are in `docs/archive/`; the contribution tracker's has a link to every review.
- **1 Jan, the API contract is final** in both repositories (`3c3851a3` and SharedDocumentation `40f9a56`), checked by Minh. The contract lock checklist is finished and removed.
- **1 Jan, eight cards Done** after a full Docker check on `dev` (`344da505`) with our own Kafka and the fake Provider Portal: #117, #120, #125, #127, #129, #130, #137 and #161. The evidence is on each card.
- **1 Jan, eleven PRs merged:** booking outcomes, cancelling and money back (#152), reviewed stays (#154), live notices in the browser (#171, #185), Team 11's 20 cities (#217), the resend button (#195),
  the payment page (#221), ratings in the fake Provider Portal (#220), the City field (#223), and Minh's #218 and #219. Tested together before the merge: 1,331 backend, 773 frontend and 64 fake Provider Portal tests.
