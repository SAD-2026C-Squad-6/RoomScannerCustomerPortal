# Usability checks · Sprint 5

One list for [#204](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/204) and [#205](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/205). Add the second page example and a link to the final evidence on the same row when both cards use a principle. Count each principle once. The cards ask for at least seven. The Excellent rubric asks for more than seven, so aim to demonstrate at least eight consistently or explain the trade-offs.

## Nielsen heuristics for the interview

These examples come from Minh’s preliminary #205 run. The #204 column comes from Nhật Anh’s first check of the other pages on 30 December ([below](#what-ran-for-204-on-30-december-2026)); it is repeated after #135. A visible control alone cannot establish that a principle holds throughout the journey.

| Principle | #205 observed example | What to verify on the final build | #204 observed example |
|---|---|---|---|
| Visibility of system status | Search shows progress. A quote shows remaining time and the total. | Verify expiry and the frequency of spoken updates. | While a payment is open, the result page says “Confirming your payment…”. After two minutes it says “We’re still confirming your payment” and offers **Check again**. |
| Match between the system and the real world | The [provider page](205-preflight/1366-provider.png) shows rooms left and the nightly price. | Compare the selected nights with the USD total. | A declined card is explained in plain words: [“Your card doesn’t have enough money. Try another card.”](204-preflight/390-payment-declined.png) |
| User control and freedom | [Delete review](205-preflight/390-dialog-delete.png) offers Cancel. Escape dismisses the idle dialog. | Check focus returns to the opener and the review remains. | After leaving Stripe’s page, the customer can go back to the payment, go back to the room or cancel the booking. |
| Consistency and standards | Events and inbox errors both offer “Try again”. | Confirm retries keep context and settle the three wording choices below. | Profile, membership and the admin list show the same red box with “Try again” when they can’t load. |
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

The visible form fields sampled had labels. ArrowRight moved the review rating from one star to two. A two-night quote showed USD 140 at both widths. The run stopped before payment. Recovery checks covered Events, Notifications and the booking retry. A complete retry pass across all groups and widths is still pending. The screenshots linked here illustrate selected states. The keyboard observations below come from focus checks.

## Proposed follow-ups before 4 January

- **Nhật Anh, coordinate with Edward on #135.** With All reviews open, Tab from Close left the dialog and the next Tab reached the site logo. In booking details, Tab from Close reached a View button behind the dialog. In Delete review, Tab moved from Cancel to Delete and then out. All three occurred at both widths. Escape closed the dialogs but left focus on the logo in two cases. Retest forward and reverse tab order, Escape and return to the exact opener. No deletion was submitted.
- **Nhật Anh.** When fixture images fail, the [provider logo](205-preflight/1366-provider.png) and [room photo](205-preflight/390-booking.png) show broken images. Reuse the [search logo fallback pattern](../../frontend/src/modules/search/ui/provider-results/ProviderLogo.jsx). Give repeated View buttons accessible names including the property and check-in date. The [quote timer](../../frontend/src/modules/booking/ui/BookingPanel.jsx) changes a status region every second. Test spoken output before changing announcements.
- **Nhật Anh and Edward, provider stars.** The [desktop rating panel](205-preflight/1366-provider.png) shows 4.0/5 with five gold stars. Check whether [the rating column](../../frontend/src/modules/provider/ui/rating-grid/RatingGrid.jsx) stretches [the star row](../../frontend/src/shared/ui/RatingStars/RatingStars.jsx) beyond the five icons. Its fill uses a percentage of the row width. Retest 0, 4, 4.5 and 5 in narrow and wide containers, independently of fixture values.
- **Tài and Edward, fixture check.** Compare Saigon River Boutique on [search](205-preflight/1366-search.png) and [details](205-preflight/1366-provider.png). The [fake PP fixture](../../tools/fake-pp/src/main/resources/fixtures/providers.json) has 4.5 and 12 reviews. Details showed 4.0 and 24. Compare the same ID, seed and data source before deciding on a fix.
- **Nhật Anh to decide** [Edward’s three wording points](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/202#issuecomment-8154634412). Suggestions for the [Standard page](205-preflight/390-events.png) and related pages are “Regional events are available with Premium”, “favorites” across customer and admin pages, and “Pending and active”, “Not reviewed” and “Past” in My Bookings. Edward owns the admin copy. Keep API field names unchanged.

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
| 11 | Homepage, search box | When the cities can’t be loaded, the City field shows the code `VN-HCM`, without a message. | Nhật Anh |
| 12 | All pages | There is no error page of our own: when a page crashes, React Router’s page with technical text shows. Seen only with a wrong date in our simulated answer, never with the real backend. | Edward |

**Still open for #204.** Nhật Anh repeats the check on `dev` after #135 and adds the Docker screenshots to the card.

**Still open for #205.** Minh repeats #205 on integrated `dev` after #135 and the live inbox changes (#171 and #185). Check loading, empty, data, errors and recovery at both widths. Record the revision, screenshots and remaining issues with an owner on the card. Add any deferred work to team notes. Keep #204 and #205 open until their own reviews and Docker evidence are complete.
