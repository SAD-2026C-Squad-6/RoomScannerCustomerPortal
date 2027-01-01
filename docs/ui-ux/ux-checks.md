# Usability checks · Sprint 5

One list for [#204](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/204) and [#205](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/205). Add the second page example and a link to the final evidence on the same row when both cards use a principle. Count each principle once. The cards ask for at least seven. The Excellent rubric asks for more than seven, so aim to demonstrate at least eight consistently or explain the trade-offs.

## Nielsen heuristics for the interview

These examples come from Minh’s preliminary #205 run. The #204 column comes from Nhật Anh’s first check of the other pages on 30 December ([below](#what-ran-for-204-on-30-december-2026)); it is repeated after #135. A visible control alone cannot establish that a principle holds throughout the journey.

| Principle | #205 observed example | What to verify on the final build | #204 observed example |
|---|---|---|---|
| Visibility of system status | Search shows progress. A quote shows remaining time and the total. | Verify expiry and the frequency of spoken updates. | While a payment is open, the result page says “Confirming your payment…”. After two minutes it says “We’re still confirming your payment” and offers **Check again**. |
| Match between the system and the real world | The [provider page](205-preflight/1366-provider.png) shows rooms left and the nightly price. | Compare the selected nights with the USD total. | A declined card is explained in plain words: [“Your card doesn’t have enough money. Try another card.”](204-preflight/390-payment-declined.png) |
| User control and freedom | [Delete review](205-preflight/390-dialog-delete.png) offers Cancel. Escape dismisses the idle dialog. | Check focus returns to the opener and the review remains. | After leaving Stripe’s page, the customer can go back to the payment, go back to the room or cancel the booking. |
| Consistency and standards | Events and inbox errors both offer “Try again”. | Recheck the same keyboard recovery across the final pages. | Profile, membership and the admin list show the same red box with “Try again” when they can’t load. |
| Error prevention | An unavailable room stops the customer before checkout. | Retest changes to availability between search and booking. | **Save changes** on the profile stays off until something has changed. **Cancel event** asks first, but see finding 1. |
| Recognition rather than recall | My Bookings groups stays by status and shows property and dates. | Check that each View action identifies the stay when read out of context. | The payment page and its result page repeat the hotel, room, dates and total. |
| Flexibility and efficiency of use | The Unread filter narrows the inbox without scanning all notices. | Repeat with keyboard input and a new live notice. | An admin lands on the events page straight after signing in. The homepage search already has a city and dates filled in. |
| Aesthetic and minimalist design | Mobile filters expand on demand. [Desktop search](205-preflight/1366-search.png) keeps them beside results. | Check filter discovery and horizontal scrolling at both widths. | The Premium checkout shows only the plan, the total and one main button. |
| Help users recognize, diagnose and recover from errors | Submitting an empty review marks each missing star group. | Rate one group. Its error should clear while the other missing groups stay flagged and existing input survives. | An empty event form marks each missing field. After a failed save, the typed name is still there. On a phone the message can be out of view, see finding 2. |

## What ran on 29 December 2026

Minh checked the production frontend build through local Docker, with test accounts, fake Provider Portal data and no MSW. The temporary build combined `dev b09f0b31` and #154 at `7fdc0d0d`. Its frontend tree matched `dev`. Each group below was inspected in Chromium at **390 × 844** and **1366 × 900** CSS pixels. These are browser viewports. Physical devices and screen-reader output remain unverified.

| Page group | Populated and loading | Empty or unavailable | Error state |
|---|---|---|---|
| Search | City and dates | No matches | Partner unavailable |
| Provider and rooms | Hotel with rooms | No rooms | Room lookup failed |
| Booking | Room details and dates | Unavailable room | Room lookup failed |
| My Bookings | Grouped stays | Empty groups within a populated account | Booking list or review lookup failed |
| Reviews | My reviews | Empty My reviews | List unavailable |
| Events | Standard and Premium views | Premium, all cities, future start filter | List unavailable |
| Notifications | Inbox and Unread | Empty All view | Inbox unavailable |

The visible form fields sampled had labels. ArrowRight moved the review rating from one star to two. A two-night quote showed USD 140 at both widths. The run stopped before payment. Recovery checks covered Events, Notifications and the booking retry. The other retry cases were outstanding on 29 December. The screenshots linked here illustrate selected states. The keyboard observations below come from focus checks.

## 31 December 2026 · Retest after #216

Minh’s AI-assisted check ran the production frontend and backend from [dev e171062e](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/tree/e171062ee633d5cb3a3ec7a86cc1686754062d05) in isolated Docker with local Kafka and fake PP. Chromium used the same two viewports as above. A1 and A2 signed in through the normal login form. External browser requests were blocked to exercise missing images.

**Recovery passed in all 14 cases.** For each of the seven groups above, pause its first data request until the loading message appears, then abort the request in the browser. Restore the connection, focus **Try again** and press Enter. At both widths the request returned 200, loading and retry controls disappeared, and the path and query stayed the same. No page-level horizontal overflow occurred during loading, error or recovery. The mobile filter opened with Enter and collapsed on request. Desktop filters stayed visible.

**Empty states.** With fake PP’s `emptyResults` enabled, search had no matches, the provider had no rooms, and the unavailable room offered no booking action. Restore the fixture after the test. A2 had empty Not Reviewed and Past groups within My Bookings and an empty My reviews page. Filtering Events from July 2030 yielded no matches. Marking the local test notices read emptied Unread.

| Check | Evidence at both widths |
|---|---|
| Provider and room | Compare the [old logo](205-preflight/1366-provider.png) and [old photo](205-preflight/390-booking.png) with the [initials and corrected stars](205-retest/1366-provider.png) and [photo fallback](205-retest/390-room.png). |
| Rating display | CP returned 4.0 from 24 reviews. Four stars filled and the fifth stayed pale. With browser-only variants of that response, no reviews showed “No ratings yet”, 4.5 partly filled the fifth star and 5 filled all five. |
| Labels | The visible fields sampled in Search and Booking had labels. All 11 View buttons in My Bookings had distinct labels. [BookingCard](../../frontend/src/modules/booking/ui/my-bookings/BookingCard.jsx) includes property, room and dates. |
| Quote | Saigon River Boutique, 16–18 February 2027, one room at USD 70 per night. [The two-night hold](205-retest/390-hold.png) showed USD 140. Two draft requests per viewport produced a changing visual timer and a stable status message between ticks. On a second hold expiring in the same minute the status cleared and reappeared. No payment was attempted. |
| Wording | Since the [29 December check](205-preflight/390-events.png), the Standard message has changed to “Regional events are available with Premium.” The UI uses “Favourites”. [The team decision](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/216#issuecomment-8215606497) keeps API field names unchanged and retains “Pending and Active”, “Not Reviewed” and “Past”. |

### Outstanding checks before 4 January

- **Edward (#135) and Nhật Anh.** Open All reviews, booking details and Delete review separately. Start on Close or Cancel. Tab and Shift+Tab both left each dialog at both widths (12 of 12 traversals). In six separate checks, pressing Escape immediately closed the dialog but never restored focus to its opener. Keep focus inside the dialog and return it to the invoking control on close. No deletion or cancellation was submitted.
- **Edward.** Search still shows 4.5 for Saigon River Boutique while details show 4.0. Align [the fake PP data](../../tools/fake-pp/src/main/resources/fixtures/providers.json) and event suggestion tests as agreed in [team notes](../team-notes.md).
- **Minh.** Repeat #205 on integrated `dev` after #135, #171 and #185, including a new live notice. Listen to both holds with a screen reader to verify the deadline is announced once per hold. This run checked status text only. Record the final build, Docker evidence and any remaining issues on the card. #204 has its own review.

## What ran for #204 on 30 December 2026

Nhật Anh checked Edward’s pages on the full Docker setup with the test data and the fake Provider Portal, in Chrome at **390 × 844** and **1366 × 900**. The build was `dev a9cfd1d1` with Edward’s open PRs #195, #197 and #214 merged in locally, because they change these pages. Loading, empty and error answers were simulated in the browser.

| Page group | With data | Loading, empty or unavailable | Error state |
|---|---|---|---|
| Homepage | Guest, customer and admin | Loading | Search and cities unavailable |
| Register and activation | A real registration, “Check your email” | Sending | Missing fields, email taken, too many attempts, service down, wrong link |
| Sign in and Google result | Email, and the extra form for new Google customers | Not checked | Wrong password, locked, not activated, phone without a code, three Google errors |
| Profile | Standard and Premium | Loading, saving | Can’t load, can’t save, wrong picture |
| Premium and checkout | Guest, Standard, Premium, expired | Loading, opening Stripe | Service down, purchase already open |
| Payment and result pages | A real held price; paid | Waiting, slow, not started, no booking | Declined, left Stripe’s page, price hold over, not found |
| Admin events | Create, edit and cancel | Loading, no events | Missing fields, can’t save, changed meanwhile, cities unavailable |

No page scrolled sideways, every field had a label, and the measured text had enough contrast. The keyboard reached every button and link we tried, with a visible focus. **Not covered:** a real Google sign-in, a real Stripe payment (“paid” and a successful activation were simulated), a physical phone and a screen reader.

### Findings of #204

**Checked again on 1 January 2027** on `dev e171062e`, with the open PRs #171, #185, #195, #197 and #221 merged in locally. Findings 1 to 4 and 6 to 10 are still there, in Chrome with the mocks. Findings 5 and 12 are unchanged in the code. Number 11 is fixed in its own PR for #204.

| # | Page | What is wrong | Who |
|---|---|---|---|
| 1 | Admin events | **Pressing Enter twice on Cancel event, or holding it, cancels the event.** The focus lands on [**Yes, cancel event**](204-preflight/390-admin-cancel.png), and the page can’t undo a cancellation. A double click with the mouse doesn’t do it. The focus could go to **Keep it**. | Edward |
| 2 | Register, admin form, profile (phone) | The message appears above the visible part of the page. After **Create account** [nothing seems to happen](204-preflight/390-register-error-out-of-view.png): the banner ends about 290 px above the visible part, and missing fields are marked out of view. The same with a failed save in the admin form and with “Profile saved”. The focus could go to the message or the first wrong field. | Edward |
| 3 | Homepage | A hotel picture that can’t load shows as a [broken image](204-preflight/390-home-pictures.png). `StayCard.jsx` has the drawn hotel already, but uses it only without an address. | Edward |
| 4 | Sign in, register, activation | The waiting time after too many attempts is an alert that changes every second, so a screen reader may read it each time. The quote timer had the same problem (#205). | Edward |
| 5 | Admin events | An event with dates in the past is saved with “is published”, but the list only shows events that haven’t ended. A wrong year can’t be corrected on the page. | Edward |
| 6 | Homepage | The rating card shows [five full stars for 4.5](204-preflight/390-home-stars.png). | Edward |
| 7 | Payment | When the price hold is over, the page shows “Price held until 09:13 (15 minutes)” [next to “This price hold has expired”](204-preflight/390-payment-expired.png), and **Pay with Stripe** stays on. | Edward |
| 8 | Admin events | **Edit** on another event throws away typed text without asking. | Edward |
| 9 | Admin events | The **Edit** and **Cancel event** buttons don’t name their event for screen readers, like **View** in My Bookings (#205). | Edward |
| 10 | Payment and Premium results | The waiting circle is squeezed to an oval on a phone (18 × 24 px). | Edward |
| 11 | Homepage, search box | When the cities can’t be loaded, the City field shows the code `VN-HCM`, without a message. Fixed: it says “City list unavailable” and asks to reload the page. | Nhật Anh |
| 12 | All pages | There is no error page of our own: when a page crashes, React Router’s page with technical text shows. Seen only with a wrong date in our simulated answer, never with the real backend. | Edward |

**Still open for #204.** Edward fixes the eleven other findings by 4 January, or they go into [team notes](../team-notes.md) with a name. Nhật Anh repeats the check on `dev` after #135 and adds the Docker screenshots to the card.
