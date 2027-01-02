# Team 12 — Milestone 2 progress tracker (by module)

_What is built, module by module. **Who** did each card is in [`M2-contribution-tracker.md`](M2-contribution-tracker.md), **what comes next** in [`team-notes.md`](team-notes.md).
Updated by Tài after every merge and when a card reaches Done. Last updated: Sat 2 Jan 2027._

**Legend:** ✓ done (merged into `dev`) · … in progress · — not started · n/a not needed. A number is the card, so a cell changes when its card moves. In the Docker
columns, the number links to the evidence on the card. Longer notes until 31 Dec are in the [archive](archive/M2-progress-tracker-december.md).

---

## 1. At a glance

| Area | Steps done | In progress | Not started |
|---|---|---|---|
| Backend (part 2: 9 rows × 7 steps, 2 not needed) | 60 of 61 | 1 | 0 |
| Frontend (part 3: 13 rows × 6 steps, 1 not needed) | 76 of 77 | 1 | 0 |
| Infrastructure and integration (part 4: 16 items) | 14 of 16 | 2 | 0 |

- **Works on `dev`, in Docker:** every Simplex and Medium flow, since 2 Jan also the event suggestions over Kafka ([#203](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/203#issuecomment-8300587046)). Minh went through them on empty databases on 1 Jan, also with wrong input and with
  five services stopped one by one: no 500 in 194 requests, and everything recovered ([#203](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/203#issuecomment-8279925196)). A payment on Stripe's test page was checked the same day ([#161](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/161#issuecomment-8278510529)).
  1,341 backend and 809 frontend tests pass.
- **Built on 2 Jan:** the headless components (#135, PR #226). Their Docker evidence is open.
- **Still to prove:** the joint test with Team 11 (#139). Until then, the partner is our fake Provider Portal.
- `main` has the state of 28 Dec. Dates and next steps: [who does what now](team-notes.md#1-who-does-what-now).

---

## 2. Backend modules

**Design** = plan merged · **Contract** = in the Internal / External contract · **Tables** = migrations · **Interface** = what other modules call · **Code** · **Tests** · **Docker** = evidence on the card.

| Module | Design | Contract | Tables | Interface | Code | Tests | Docker | Main PRs | Still open |
|---|---|---|---|---|---|---|---|---|---|
| `account`: register, activate, sign in, Google, lockout | ✓ #40 #41 | ✓ | ✓ #76 | ✓ #71 | ✓ #82 #128 | ✓ | ✓ [#82](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/82#issuecomment-7998383699) [#128](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/128#issuecomment-8156962837) | #96, #100, #159 | One real activation email in Mailtrap |
| `account`: profile, avatar | ✓ #40 | ✓ | ✓ #76 | n/a | ✓ #83 | ✓ | ✓ [#83](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/83#issuecomment-8068349793) | #97, #153, #167 | |
| `search`: cities, search, provider rooms | ✓ contract | ✓ | ✓ #75 | ✓ #72 | ✓ #80 #117 | ✓ | ✓ [#80](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/80#issuecomment-8115318304) [#117](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/117#issuecomment-8278506383) | #110, #149, #217 | A room without a price (#139) |
| `bookingpayment`: quote, order, Stripe, outcomes, cancelling, My Bookings | ✓ #33 | ✓ | ✓ #75 | ✓ #72 | ✓ #79 #117 #120 #127 | ✓ | ✓ [#79](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/79#issuecomment-8119275556) [#120](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/120#issuecomment-8278506396) [#127](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/127#issuecomment-8278503790) | #114, #150, #151, #176, #152, #154 | |
| `premium`: purchase, status, end of membership | ✓ #34 | ✓ | ✓ #77 | ✓ #73 | ✓ #84 #124 | ✓ | ✓ [#84](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/84#issuecomment-8119277803) | #112, #179 | |
| `eventnotification`: events, favourites, admin events, reminder | ✓ #34 | ✓ | ✓ #77 | ✓ #73 | ✓ #85 #132 #136 | ✓ | … #132 #136 (✓ [#85](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/85#issuecomment-8119277887)) | #113, #177, #192 | Docker evidence of the reminder and the event notices |
| `eventnotification`: inbox, emails, live notices | ✓ #35 #42 | ✓ | ✓ #78 | ✓ #74 | ✓ #88 #129 | ✓ | ✓ [#88](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/88#issuecomment-8117520803) [#129](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/129#issuecomment-8142677033) | #111, #101, #190 | |
| `review`: write, edit, delete, rating statistics | ✓ #36 | ✓ | ✓ #125 | ✓ #125 | ✓ #125 #126 | ✓ | ✓ [#125](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/125#issuecomment-8278506552) | #99, #175, #155 | Runs only with the `reviews` profile, which the full setup switches on |
| `shared`: errors, Redis, object storage, Kafka, dev user | ✓ #26 | ✓ | ✓ #26 | n/a | ✓ #26 #29 #117 | ✓ | ✓ [#81](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/81#issuecomment-7901091148) [#29](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/29#issuecomment-7998391921) | #63, #67, #141 | |

---

## 3. Frontend modules

**Plan** = page plan merged · **Mocks** = MSW answers · **Pages** = built · **Real backend** = no mocks · **Mobile + desktop** · **Docker** = evidence on the card.

| Module | Plan | Mocks | Pages | Real backend | Mobile + desktop | Docker | Main PRs | Still open |
|---|---|---|---|---|---|---|---|---|
| Layout, app shell and homepage | ✓ #44 | ✓ #27 | ✓ #87 #144 | ✓ #87 | ✓ #87 #145 | ✓ [#87](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/87#issuecomment-8119363088) | #108, #146, #147, #202 | UX findings 3, 6 and 12 |
| `auth`: register, activate, sign in, Google | ✓ #44 | ✓ #44 | ✓ #87 #128 | ✓ #87 | ✓ #87 | ✓ [#87](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/87#issuecomment-8119363088) [#128](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/128#issuecomment-8156962837) | #108, #115, #100, #195 | UX findings 2 and 4 |
| `profile` | ✓ #44 | ✓ #44 | ✓ #87 | ✓ #87 | ✓ #87 | ✓ [#87](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/87#issuecomment-8119363088) | #108, #197 | UX finding 2 |
| `search` | ✓ #45 | ✓ #45 | ✓ #89 | ✓ #89 | ✓ #89 | ✓ [#89](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/89#issuecomment-8115318723) | #61, #94, #223, #226 | |
| `provider`: provider page, room list | ✓ #45 | ✓ #45 | ✓ #89 | ✓ #89 | ✓ #89 | ✓ [#89](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/89#issuecomment-8115318723) | #61, #94, #165, #187, #226 | |
| `room`: room detail | ✓ #45 | ✓ #45 | ✓ #89 | ✓ #89 | ✓ #89 | ✓ [#89](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/89#issuecomment-8115318723) | #61, #216 | |
| `booking`: booking step, My Bookings | ✓ #45 | ✓ #45 | ✓ #89 | ✓ #89 | ✓ #89 | ✓ [#89](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/89#issuecomment-8115318723) [#120](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/120#issuecomment-8278506396) | #61, #172, #216, #226 | |
| `payment`: booking payment, result page | ✓ #43 | ✓ #43 | ✓ #86 | ✓ #133 | … #204 | ✓ [#133](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/133#issuecomment-8126751765) | #109, #178, #183, #196, #221 | Checked at both sizes, PR #222 is in review; UX findings 7 and 10 |
| `membership`: Premium purchase and status | ✓ #43 | ✓ #43 | ✓ #86 | ✓ #86 | ✓ #86 | ✓ [#86](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/86#issuecomment-8119278001) | #109, #148, #202 | UX finding 10 |
| `event`: events list, favourites | ✓ #46 | ✓ #46 | ✓ #137 | ✓ #137 | ✓ #137 | ✓ [#137](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/137#issuecomment-8278508630) | #162, #174, #216, #226 | |
| `notification`: inbox, live notices | ✓ #46 | ✓ #46 | ✓ #137 | ✓ #137 #130 | ✓ #137 | ✓ [#137](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/137#issuecomment-8278508630) [#130](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/130#issuecomment-8278508617) | #162, #171, #185 | |
| `rating`: write a review, my reviews, hotel ratings | ✓ #46 | ✓ #46 | ✓ #137 | ✓ #137 | ✓ #137 | ✓ [#137](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/137#issuecomment-8278508630) | #162, #174, #226 | |
| `admin`: admin events page | n/a | ✓ #134 | ✓ #134 | ✓ #134 | ✓ #134 | ✓ [#134](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/134#issuecomment-8146779342) | #194, #214 | UX findings 1, 2, 5, 8 and 9; **number 1 first** |

The UX findings are numbered in [this comment on #204](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/204#issuecomment-8272255319). `admin` was built without a page plan.

---

## 4. Infrastructure and integration

| Item | Status | Card (PRs) | Note |
|---|---|---|---|
| Backend skeleton (Spring Boot, one package per module) | ✓ | #26 (#63) | |
| Frontend skeleton (React + Vite, routing, API client, MSW) | ✓ | #27 (#47) | |
| CI (build and test, `CI result` required) | ✓ | #31 (#54) | Two small points left for Edward |
| Docker data stores (core Postgres, 2 review shards, 2 Redis, RustFS) | ✓ | #28 (#60) | |
| Backend and frontend Dockerfiles | ✓ | #81 (#95, #157, #168) | The plain stack runs the default profile |
| One command for the full stack, with test data | ✓ | [#161](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/161#issuecomment-8278510529) (#169) | Guide: [`full-stack.md`](setup/full-stack.md) |
| Dev profile with a fake signed-in user | ✓ | [#29](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/29#issuecomment-7998391921) (#67) | Off in Docker |
| Seed-data plan | ✓ | #32 (#69) | |
| Seed-data loader | ✓ | #30, #122, #138 (#107, #143, #173) | Test data only with `dev` or `test-data`; countries, currencies and cities are in every profile |
| Module rules checked by a test in every build | ✓ | [#102](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/102#issuecomment-8106115770) (#142) | [Team rules §2](team-rules.md#2-backend) |
| API contract | ✓ | #131 (#70, #116, #163) | Final since 1 Jan, in both repositories; Team 11's last answers are open |
| Kafka topics and message rules with Team 11 | ✓ | #37 (#66) | [`37-kafka-topics-freeze.md`](plans/infra/37-kafka-topics-freeze.md) |
| Partner (PP) stub inside the backend | ✓ | #72, #121 (#93, #140) | The default, when Kafka is off |
| Fake Provider Portal | ✓ | [#118](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/118#issuecomment-8128489336), [#119](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/119#issuecomment-8128489809) (#180, #181, #182, #220) | Answers every request and sends its own messages |
| Partner link over Kafka | … | [#117](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/117#issuecomment-8278506383), #120, #132 (#141, #149, #151, #152, #192) | All requests and answers are built; the event notices ran in Docker on 2 Jan (#203), the evidence still has to go on #132 |
| Joint test on Team 11's broker | … | #38, #139 (#98, #189, #217) | Waits for their address, our login and a new day |

---

## 5. Requirement coverage (what the rubric checks)

Simplex must work for a pass, Medium is needed for "Good", Ultimo earns the bonus.

| Feature (SRS) | Simplex | Medium | Ultimo | Still open |
|---|---|---|---|---|
| Registration (CP-REG) | ✓ #82 #87 | ✓ #82 #87 | ✓ Google #128 | |
| Login and session (CP-LOGIN) | ✓ #82 #87 | ✓ lockout, sign out #82 | ✓ refresh cookie #82, Google #128 | |
| Profile (CP-PROFILE) | ✓ #83 #87 | ✓ avatar #83 #87 | n/a (left out of our scope in Milestone 1) | |
| Search (CP-SEARCH) | ✓ #80 #89 | ✓ #80 #89 | ✓ over Kafka #117 | With Team 11 itself: #139 |
| Booking (CP-BOOK) | ✓ #79 #89 | n/a | n/a | |
| Payment and money (CP-MONEY) | ✓ booking confirmed #120 | ✓ Stripe #79 #133, cancelling and money back #120 | ✓ over Kafka #117 #120 | With Team 11 itself: #139 |
| Premium (CP-SUB) | ✓ #84 #86 #124 | n/a | n/a | |
| Regional events (CP-EVENT) | ✓ #85 #134 | ✓ list and favourites #85 #137, suggestions #132 | ✓ reminder #136, notices over Kafka #132 | Docker evidence of #132 and #136 |
| Reviews and ratings (CP-RATING) | ✓ #125 #137 | ✓ #125 #126 | ✓ shards and rating cache #125 | |
| Notifications (§9) | ✓ inbox #88 #137 | ✓ emails #88 | ✓ live notices #129 #130 | |

"n/a" for Booking and Premium: the SRS has only Simplex requirements there. Headless components (FE-U01, FE-U02) are a frontend Ultimo point: #135, built in PR #226 (2 Jan).
