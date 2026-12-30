# Usability checks · Sprint 5

One list for [#204](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/204) and [#205](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/205). Add the second page example and a link to the final evidence on the same row when both cards use a principle. Count each principle once. The cards ask for at least seven. The Excellent rubric asks for more than seven, so aim to demonstrate at least eight consistently or explain the trade-offs.

## Nielsen heuristics for the interview

These examples come from Minh’s preliminary #205 run. The #204 column is for Nhật Anh’s independent check of the other pages. Use the last column for observations and the evidence link. No #204 results are claimed here. A visible control alone cannot establish that a principle holds throughout the journey.

| Principle | #205 observed example | What to verify on the final build | #204 evidence |
|---|---|---|---|
| Visibility of system status | Search shows progress. A quote shows remaining time and the total. | Verify expiry and the frequency of spoken updates. | Pending |
| Match between the system and the real world | The [provider page](205-preflight/1366-provider.png) shows rooms left and the nightly price. | Compare the selected nights with the USD total. | Pending |
| User control and freedom | [Delete review](205-preflight/390-dialog-delete.png) offers Cancel. Escape dismisses the idle dialog. | Check focus returns to the opener and the review remains. | Pending |
| Consistency and standards | Events and inbox errors both offer “Try again”. | Confirm retries keep context and settle the three wording choices below. | Pending |
| Error prevention | An unavailable room stops the customer before checkout. | Retest changes to availability between search and booking. | Pending |
| Recognition rather than recall | My Bookings groups stays by status and shows property and dates. | Check that each View action identifies the stay when read out of context. | Pending |
| Flexibility and efficiency of use | The Unread filter narrows the inbox without scanning all notices. | Repeat with keyboard input and a new live notice. | Pending |
| Aesthetic and minimalist design | Mobile filters expand on demand. [Desktop search](205-preflight/1366-search.png) keeps them beside results. | Check filter discovery and horizontal scrolling at both widths. | Pending |
| Help users recognize, diagnose and recover from errors | Submitting an empty review marks each missing star group. | Rate one group. Its error should clear while the other missing groups stay flagged and existing input survives. | Pending |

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

**Still open.** Minh repeats #205 on integrated `dev` after #135 and the live inbox changes (#171 and #185). Check loading, empty, data, errors and recovery at both widths. Record the revision, screenshots and remaining issues with an owner on the card. Add any deferred work to team notes. Keep #204 and #205 open until their own reviews and Docker evidence are complete.
