# Search, booking and My bookings pages — components and API calls (#45)

**Card:** #45 · **Owner:** Ngọc Tài · **Assignee:** Nhật Anh · **Reviewer:** Edward
**Sources:** FE Booking component diagram (`docs/diagram/m1_diagram/FE docs/FE-component-diagrams.md` §3), API contract
(External §4, 6b; Internal §4, 5b, 7f, 7g, 7h, 7j), squad meeting #3 (11 Dec), team notes (13 Dec), wireframes
§03 Search & accommodation and §06 Bookings (`docs/ui-ux/sections/`).
**Mocks:** `search.js`, `provider.js` and `booking.js` in `frontend/src/mocks/handlers/`.

Each page lists its components by layer, the API calls it makes, what it reads or writes in Shared state, and the
states it shows. **Built** means the code is there: the first version from #45, with the review changes from #89 (§8).

---

## 1. Pages at a glance

| Page (`src/pages/`) | Route | Composes | Wireframe | API calls | Sign-in | Status |
|---|---|---|---|---|---|---|
| **SearchPage** | `/search` | `SearchResults` (Search) | §03, search results (desktop and mobile) | `GET /cities`, `GET /search` | No | Built |
| **ProviderPage** | `/providers/:providerId` | `ProviderDetails` (Provider) | §03, provider page | `GET /providers/{providerId}/rooms`, `GET /providers/{providerId}/rating-stats` | Only for the ratings | Built |
| **RoomDetailPage** | `/providers/:providerId/rooms/:roomId` | `RoomDetails` (Room), `BookingPanel` (Booking) | §03, room detail | `GET /providers/{providerId}/rooms`, `POST /orders` | Only to request a booking | Built |
| **MyBookingsPage** | `/bookings` | `BookingTable` (Booking) | §06, booking groups and details modal | `GET /bookings/me`, `GET /orders/{orderId}`, `POST /orders/{orderId}/cancel` | Yes | Built |

- **Guests can search and browse** without signing in (decided 13 Dec). Signing in is needed from the quote onwards:
  **Request booking** sends a guest to `/login` and then back to the same room.
- **Ratings need signing in.** A guest sees the rooms and "Sign in to see ratings" (§3.2).
- The route `/bookings` is behind the `RequireSignedIn` guard.
- The notification bell and the toasts in wireframe §06 belong to #46. My bookings only reloads when a booking
  notification arrives.

---

## 2. Components

### 2.1 Search module (exports `SearchResults`) — built

| Layer | Component | Does | Used by |
|---|---|---|---|
| UI | **SearchResults** | Connects the hooks to the presentation components below; opens the provider page | SearchPage |
| UI | **SearchBar**, **CitySelect** | City, keyword, check-in, check-out, **Search** button. When the cities can't be loaded, the field says "City list unavailable", and a search still uses the chosen city (#204) | SearchResults |
| UI | **FilterSidebar**, **CheckboxGroup** | Filter groups and **Apply filters**; folded behind a **Filters** button on small screens | SearchResults |
| UI | **ProviderGrid**, **ProviderCard**, **ProviderLogo** | Result cards in 1, 2 or 3 columns, in PP's order; **View rooms** opens the provider page with the same search. The rating uses `RatingLabel` | SearchResults |
| UI | **ResultsLoading**, **ResultsEmpty**, **LoadMore** | The states in §5 | SearchResults |
| Hook | **useSearchCriteria** | What the customer is typing and what was submitted; date checks; reads the search from the link and writes it there | SearchResults |
| Hook | **useProviderSearch** | Runs the search, adds the next page, keeps the error; drops answers of an older search | SearchResults |
| Hook | **useCities** | The cities for the dropdown: Vietnam and Australia only, sorted. The shared `useAllCities` loads them | SearchResults |
| Service | **searchService** | `GET /search`; `toSearchParams` and `fromSearchParams` are the only place that knows the query fields | useProviderSearch |
| Constants | **searchOptions** | Codes and labels of the filters. Provider types and services come from `shared/config/`, because other modules show them too | UI, hooks, utils |

### 2.2 Booking module (exports `BookingPanel`, `BookingTable`) — built

| Layer | Component | Does | Used by |
|---|---|---|---|
| UI | **BookingPanel** | Booking request: dates, rooms, guests, price, price hold. Props: `providerId`, `roomId`, `pricePerNight`, `maxRooms`, `checkIn`, `checkOut` | RoomDetailPage |
| UI | **Stepper**, **PriceSummary** | One − / + counter · the estimate, then the exact quote | BookingPanel |
| UI | **BookingTable** | The three groups: Pending and Active, Not Reviewed, Past | MyBookingsPage |
| UI | **BookingCard** | One booking with the actions of its group | BookingTable |
| UI | **BookingDetail** | Details modal; **Try again** when the booking can't be loaded | BookingCard |
| Hook | **useBookingForm** | Form values and input rules; no API call | BookingPanel |
| Hook | **useBookingQuote** | Requests the quote; **writes the booking draft** | BookingPanel |
| Hook | **useCountdown** | Seconds left of the price hold | BookingPanel |
| Hook | **useMyBookings** | Loads the groups, and again when a booking notice arrives | BookingTable |
| Hook | **useCancelBooking** | Sends the cancellation, keeps the exact error | BookingCard |
| Hook | **useBookingDetails** | Loads one booking, and again when a notice about it arrives | BookingDetail |
| Service | **bookingQuoteService** | `POST /orders` | useBookingQuote |
| Service | **myBookingsService** | `GET /bookings/me` | useMyBookings |
| Service | **bookingCancelService** | `POST /orders/{orderId}/cancel` | useCancelBooking |
| Service | **bookingDetailService** | `GET /orders/{orderId}` | useBookingDetails |
| Constants | **BookingStatus** | Labels for the booking, payment and payout codes | BookingCard, BookingDetail |

### 2.3 Provider module (exports `ProviderDetails`) — built

| Layer | Component | Does | Used by |
|---|---|---|---|
| UI | **ProviderDetails** | Reads the search from the link, calls the two hooks, puts the four parts together: header on top, then rooms and reviews on the left and the ratings in a side panel on the right (one column on a phone: rooms, ratings, reviews) | ProviderPage |
| UI | **ProviderHeader** | Without a box: logo in an arch, type and city, name, overall rating (`RatingLabel`) and number of reviews, which links down to the reviews; **Back to Search** | ProviderDetails |
| UI | **RatingGrid**, **RatingGroup** | Side panel: overall average with stars; Service, Friendliness and Room, each with its average as a bar and its top 3 feedback options (count and percentage). **See all feedback** shows the rest in every group | ProviderDetails |
| UI | **RoomList**, **RoomRow** | Room name, "[n] rooms left", price per night (large), **View details**; **Show all rooms** after a filtered search | ProviderDetails |
| UI | **ReviewList**, **ReviewCard** | The 4 newest reviews as quotes with stars (`RatingStars`); **See all reviews** when there are more | ProviderDetails |
| UI | **AllReviews** | Window with every loaded review and **Load more reviews** | ReviewList |
| Hook | **useProviderRooms** | Loads the rooms for the search in the link | ProviderDetails |
| Hook | **useProviderRatings** | Loads the statistics and the 20 newest reviews; adds the next 20, or starts again when the reviews changed | ProviderDetails |
| Service | **providerService** | `GET /providers/{providerId}/rooms`, `GET /providers/{providerId}/rating-stats` | useProviderRooms, useProviderRatings |

The statistics and reviews are part of this module, as in `CP-frontend-container.md` ("Rooms, rating stats, reviews").
The Rating module (#46) keeps the review form and My reviews.

### 2.4 Room module (exports `RoomDetails`) — built

| Layer | Component | Does | Used by |
|---|---|---|---|
| UI | **RoomDetails** | Reads the search from the link, calls the hook, shows the room and, next to it, the booking panel that the page gives it | RoomDetailPage |
| UI | **RoomGallery** | One large photo; the small ones under it choose which | RoomDetails |
| UI | **RoomInfo** | Name, provider, "[n] rooms left", Premium discount, amenities, description | RoomDetails |
| UI | **AmenityList** | The names of the room's services | RoomInfo |
| Hook | **useRoomDetails** | Finds the room with `roomId` in the provider's room list | RoomDetails |
| Service | **roomService** | `GET /providers/{providerId}/rooms` | useRoomDetails |

RoomDetailPage gives `RoomDetails` a function, `renderBookingPanel({ room, cityId, checkIn, checkOut })`, that draws
`BookingPanel` with the room's price, the rooms left and the searched city and dates. The two modules never import each other
(FE-M02), and the panel only appears for a room that was found.

### 2.5 Shared parts

- **Common UI:** `Button`, `Label`, `ErrorBox` (the error of one part of a page, with **Try again**).
- **`RatingLabel`** (`shared/ui`): "4.6 / 5", or "No ratings yet" for `null`. One component for every page
  that shows a rating, also in #46.
- **Amenities** (`shared/config/amenities.js`): codes and labels of the services, for the search filter and the room page.
- **Formatting** (`shared/format`): `formatMoney`, `formatDateRange`, and the stay rules used by both search and
  booking: `defaultStayDates`, `stayDatesError`, `nightsBetween`.

| Store | Read by | Written by |
|---|---|---|
| `bookingDraft` | Payment (#43) | **useBookingQuote**; Payment clears it after a successful payment |
| `auth` (`useSession`) | BookingPanel; ProviderDetails | Auth module |
| `notifications` | useMyBookings | Notification module |

---

## 3. Search and rooms

### 3.1 Search — `/search`

```
GET /cities
→ 200 { cities: [{ cityId, name, countryCode, timeZone }] }

GET /search?cityId=VN-HCM&checkIn=2027-01-15&checkOut=2027-01-18&pageSize=20
           &keyword=wifi&providerTypes=HOMESTAY&roomTypes=SINGLE_TWIN,DOUBLE&amenities=FREE_WIFI&cursor=…
→ 200 { providers: [{ providerId, name, logoUrl, type, overallRating, amenities[], roomTypes[],
                      roomSummaries: [{ roomId, roomType, quantityAvailable, pricePerNight }] }],
        nextCursor }
→ 504 PARTNER_TIMEOUT · 502 PARTNER_UNAVAILABLE
```

| Field | Sent | From |
|---|---|---|
| `cityId`, `checkIn`, `checkOut`, `pageSize` (20) | Always | Search bar (opens on Ho Chi Minh City, 3 nights from tomorrow) |
| `keyword` | When filled | Search bar |
| `providerTypes`, `roomTypes`, `amenities` | When ticked | Filters |
| `cursor` | For the next page | `nextCursor` of the last answer |

- **Lazy loading** (CP-SEARCH-M02): only 20 providers are loaded at a time. The next 20 load when the customer scrolls
  near the end of the list, until `nextCursor` is `null`. A **Load more providers** button does the same for keyboard users.
- **Two buttons, two parts.** **Search** sends the search bar and **Apply filters** sends the ticked boxes. Each
  keeps the other part as last submitted. Nothing is sent while typing.
- **The link carries the search.** Both buttons write it there: `/search?cityId=AU-SYD&checkIn=…&amenities=KITCHEN`. The page
  opens with the search in the link, so going back from a provider keeps it, and an event notification can open
  `/search?cityId=VN-VTR` (Internal contract, `searchLink`). No city: Ho Chi Minh City. Missing or past dates: the default stay.
- **Filter rule** (PP applies it): city and provider type narrow; keyword, room types and amenities combine with OR.
- **Order:** the cards stay in PP's order and are never re-sorted, so pages don't repeat or skip a provider.
- **Dates:** check-in not in the past, check-out after check-in, at most 30 nights. Otherwise a message shows and
  **Search** is blocked.
- **On the card:** the type as a label, the searched city, the lowest `pricePerNight` in `roomSummaries` (only the rooms that match), and
  "No ratings yet" when `overallRating` is `null`.

### 3.2 Provider page — `/providers/:providerId`

```
GET /providers/{providerId}/rooms?cityId=AU-SYD&checkIn=2027-01-15&checkOut=2027-01-18&pageSize=20&amenities=KITCHEN
→ 200 { rooms: [{ roomId, branchId, name, quantityAvailable, pricePerNight, images[], amenities[],
                  premiumDiscount: { packageId, name, type, value, currency, effectiveUntil } | null }] }
→ 504 PARTNER_TIMEOUT · 502 PARTNER_UNAVAILABLE · 404 NOT_FOUND (unknown hotel, or none of its rooms is for sale)

GET /providers/{providerId}/rating-stats?commentsCursor=…
→ 200 { providerId, overall: { average, count },
        subcategories: { service, friendliness, room: { average, count, feedback[] } },
        totalReviews, comments: [{ reviewId, overallStars, comment, createdAt }], commentsCursor }
→ 401 without a token · 409 COMMENTS_CHANGED
```

- **The link carries the search.** The room list takes the same fields as search, and `cityId` is required. **View rooms**
  therefore opens `/providers/{id}?cityId=…&checkIn=…&checkOut=…&amenities=…`, and **View details** passes the same
  search on to the room page. A reload or a shared link still works.
- **Filters apply room by room.** Services and room types belong to a room, so a search for Kitchen lists only the rooms
  with a kitchen (CP-SEARCH-S03, "each matching room summary"). PP does the filtering; the page lists every room it gets.
  **Show all rooms** takes the keyword, room types and services out of the link. **Back to Search** still has them: the
  original search travels in the router's `state`.
- **Name, logo and type** are not in the room list. The search page passes them in the router's `state`, which survives a
  reload but not a shared link: the title is then "Accommodation provider" (§7, question 3). When a guest signs in with a
  password from this page or the room page, the login page gives the `state` back (`fromState`, next to `from`), so the
  name, logo and type stay.
- **Ratings and reviews are one call.** It brings the 20 newest reviews: 4 are on the page, the others in the window.
  `commentsCursor` gets the next 20.
- **Layout** (agreed with Nhat Anh on #145): rooms come first and the ratings sit beside them, like the booking panel on
  the room page. The wireframe has the statistics above the rooms (§7).
- **Guests:** `rating-stats` is only for signed-in customers (security plan §8, PR #49), so the page doesn't
  call it for a guest. The rating panel shows "Sign in to see ratings" with a link to `/login`, which brings the customer back
  to the same page. The header has no rating and the reviews box is hidden.
- **Reviews that change while loading more:** `409 COMMENTS_CHANGED`. The list starts again from the first 20, so old and new
  reviews never mix (agreed with Team 11, team notes 13 Dec). A short message explains the jump, until the next
  **Load more reviews** or until the window closes.
- The two calls are independent: if one fails, the rest of the page still shows.

### 3.3 Room detail — `/providers/:providerId/rooms/:roomId`

- **There is no call for one room.** The page loads the provider's room list again, with the search in the link, and picks
  the room with `roomId`. If it is not in the list: "This room is not available for your dates."
- **Availability depends on the dates.** The contract sends no dates with a room: PP receives `checkIn` and `checkOut`, and
  `quantityAvailable` counts the rooms free on every night. If PP later sends more, such as the free dates of a room, the
  places to change are `RoomInfo` (to show them), `useBookingForm` (to limit the dates) and the mock in `provider.js`.
- **The booking panel** opens with the searched dates. `quantityAvailable` limits the rooms only for those dates. For other
  dates, PP checks the rooms in the quote (`409 INSUFFICIENT_AVAILABILITY`).
- **Premium discount** is only information. The real discount comes with the quote.

---

## 4. Booking

### 4.1 Booking step — `BookingPanel`, then `/payment`

1. The customer chooses dates, rooms, adults and children, and types the name of the guest who checks in.
   **useBookingForm** checks: check-out after check-in, at least 1 room and 1 adult, rooms ≤ adults + children,
   rooms ≤ rooms left, a name with a letter (this one only after the click). The panel shows an estimate.
2. **Request booking** → `bookingQuoteService.createDraftOrder(stay)`:

```
POST /orders
{ providerId, roomId, checkIn, checkOut, quantity, adults, children, guestName, cityId }   // the city of the search
→ 201 { orderId, status: "DRAFT", providerName, roomName, checkIn, checkOut, nights, quantity, adults, children,
        timeZone, membershipAtQuote, price: { subtotal, discount, total }, expiresAt, … }
→ 400 VALIDATION_FAILED · 409 INSUFFICIENT_AVAILABILITY · 502 PARTNER_UNAVAILABLE · 504 PARTNER_TIMEOUT
```

3. The panel shows the exact price (with the Premium discount, if any) and "Price held for 15:00", counting down to
   `expiresAt`. Nothing is reserved yet. A screen reader hears "Price held until [time]" once, not every second, and once
   that the hold has expired: both are written into one status that is on the page from the start, empty (#205). It is empty
   again while a new price is asked for, so the new hold is read out too.
4. **useBookingQuote** saves the booking draft for the Payment module:

| Fields | For |
|---|---|
| `orderId`, `expiresAt` | Paying, and the countdown |
| `subtotal`, `discount`, `total` | The price |
| `providerId`, `roomId`, `providerName`, `roomName`, `checkIn`, `checkOut`, `nights`, `quantity`, `adults`, `children` | A copy of the stay, only for display |
| `roomLink` | **Back to room** on the payment page: the path and search of the room page. The room page needs `cityId` and the dates in its link, and the other fields have no `cityId` |

   `setDraft` in `bookingDraftStore.js` names these fields and saves nothing else. A new field must be added there first.

5. **Continue to payment** opens `/payment`. From here the Payment module takes over
   (`payment-premium-pages.md` §3.1, #43).

If the customer changes the form after the quote, the held price disappears and a new quote is needed.

### 4.2 My bookings — `/bookings`

```
GET /bookings/me
→ 200 { pendingActive: [], notReviewed: [], past: [] }     each item: { orderId, bookingRef, providerId, providerName,
        roomName, checkIn, checkOut, quantity, total, status, returnPayoutStatus, cancellationStatus, reviewId }

GET /orders/{orderId}
→ 200 { …the same fields, paymentStatus, failureReason, expiresAt }
→ 404 ORDER_NOT_FOUND

POST /orders/{orderId}/cancel      { reason: null }
→ 202 { orderId, bookingRef, cancellationStatus: "REQUESTED" }
→ 404 ORDER_NOT_FOUND · 409 NOT_CANCELLABLE · 409 CANCELLATION_WINDOW_CLOSED
```

- The backend does the grouping (decision FB4 on the Booking sheet).

| Group | Actions |
|---|---|
| Pending and Active | **View** (its name for a screen reader has the hotel, room and dates, #205), and **Request cancellation** for `PENDING_APPROVAL` and `CONFIRMED` |
| Not Reviewed | **View** + **Write review** (opens `/reviews/new?bookingRef=…`, #46) |
| Past | **View**; a reviewed booking also has a "Reviewed" label |

- `202` only means PP has been asked. The page loads the list again: the row shows "Cancellation requested" and the
  booking keeps its status until PP answers. The result arrives as a notification; until live notices are merged (#130), it shows after a reload.
- **`cancellationStatus`** (7f) keeps the row right after leaving the page or a reload: `REQUESTED` shows "Cancellation
  requested" and the disabled **Pending** button; `REJECTED` (PP refused) adds "The hotel refused the cancellation. The
  booking stays as it is." under the room; `null` shows the booking as usual.

---

## 5. States

| Page | State | When | Shows |
|---|---|---|---|
| Search | Loading | Waiting for `GET /search` | "Loading providers…" |
| Search | Empty | `providers: []` | "No stays match your search. Try another city or fewer filters." |
| Search | Partner unavailable | `504 PARTNER_TIMEOUT` (the backend stops after 5 s) | "Provider Portal is not responding. Please try again." + **Try again** |
| Search | Next page | `nextCursor` is set and the end of the list is near | "Loading more providers…" |
| Search | Next page failed | Any error on the next page | The list stays; the message + **Try again** for that page. It does not retry by itself |
| Search | Other error | `NETWORK_ERROR`, 4xx, 5xx | The error's message + **Try again** |
| Provider | Rooms loading | Waiting for `GET /providers/{id}/rooms` | "Loading rooms…" |
| Provider | No rooms | `rooms: []` | "No rooms available for your dates." |
| Provider | Filtered | The search had a keyword, room type or service | "Showing rooms that match your search." + **Show all rooms** |
| Provider | No search in the link | `cityId` or a date is missing | "Choose a city and dates in Search to see the rooms" (link) |
| Provider | Partner unavailable | `504 PARTNER_TIMEOUT` on the rooms | The search page's message + **Try again**, only in the rooms box |
| Provider | Guest | Not signed in | "Sign in to see ratings" (link) in the rating box; the rooms as usual, no reviews box |
| Provider | Ratings failed | Any error on `rating-stats` | The message + **Try again** in the rating box; the reviews box is hidden |
| Provider | Not rated | `totalReviews: 0` | "No ratings yet", "No reviews yet" |
| Provider | Reviews changed | `409 COMMENTS_CHANGED` on the next 20 | The newest 20 reviews again, with the message "The reviews have changed. Showing the newest ones." until the next **Load more reviews** or until the window closes |
| Provider | Next reviews failed | Any other error on the next 20 | The loaded reviews stay; the message + **Try again** |
| Room | Loading | Waiting for `GET /providers/{id}/rooms` | "Loading room…" |
| Room | Not available | The room is not in the list | "This room is not available for your dates.", no booking panel |
| Room | Partner unavailable | `504 PARTNER_TIMEOUT` | The search page's message + **Try again** |
| Room | No search in the link | `cityId` or a date is missing | "Choose a city and dates in Search to see this room" (link) |
| Room | No photos | `images: []` | "No photos yet" |
| Room | A photo can't be loaded | its link fails | "This photo can't be loaded" in its place; the other photos still open (#205) |
| Booking step | Input error | A rule in §4.1 is broken | The rule, in red; **Request booking** is disabled |
| Booking step | Price held | `201` | "Price held for [mm:ss]" + **Continue to payment** |
| Booking step | Hold expired | `expiresAt` has passed | "The price hold has expired. Request your booking again." |
| Booking step | Rooms gone | `409 INSUFFICIENT_AVAILABILITY` | "These rooms are no longer available for your dates." |
| Booking step | Partner unavailable | `504 PARTNER_TIMEOUT` | "The hotel did not answer in time. Please try again." |
| Booking step | Partner unreachable | `502 PARTNER_UNAVAILABLE` | "The hotel cannot be reached right now. Please try again in a moment." |
| My bookings | Loading / error | Waiting for, or failed, `GET /bookings/me` | "Loading your bookings…" / the message + **Try again** |
| My bookings | Empty group | The group has no bookings | One line per group, e.g. "No past bookings." |
| My bookings | Cancellation requested | `202`, or `cancellationStatus: "REQUESTED"` | "Cancellation requested" label, disabled **Pending** button |
| My bookings | Cancellation refused | `cancellationStatus: "REJECTED"` | "The hotel refused the cancellation. The booking stays as it is." |
| My bookings | Stay has started | `409 CANCELLATION_WINDOW_CLOSED` | "This booking can no longer be cancelled: the stay has started." |
| My bookings | Not cancellable | `409 NOT_CANCELLABLE` | "This booking cannot be cancelled right now." |

---

## 6. Mock responses (MSW)

Turn on with `VITE_USE_MOCKS=true`. To see each state:

| Do this | Answer | State |
|---|---|---|
| Search in Ho Chi Minh City, no filters | 24 providers in two pages: 20 and 4 | Results, next page |
| Search in Brisbane | `providers: []` | Empty |
| Open `/search?cityId=VN-VTR` | 1 provider in Viet Tri | Link of an event notification |
| Search for `timeout` | `504 PARTNER_TIMEOUT` | Partner unavailable |
| Open **Harborview Hostel** (Sydney) | Two rooms, 128 reviews | Provider page, next reviews |
| Tick Kitchen, then open **Mai House** (Ho Chi Minh City) | Only the double room | Filtered, **Show all rooms** |
| Open **Nha Be Garden Motel** (Ho Chi Minh City) | 2 reviews | No **See all reviews** |
| Open **Banana Leaf Homestay** (Ho Chi Minh City) | No ratings | Not rated |
| Open **Circular Quay Hotel** (Sydney), **See all reviews**, then **Load more reviews** twice | 20 more, then `409 COMMENTS_CHANGED` | Reviews changed: the newest 20 again, with the message. The next **Load more reviews** works and the message goes away |
| Add `&keyword=timeout` to a provider page's link | `504 PARTNER_TIMEOUT` for the rooms | Partner unavailable |
| Open **Harborview Hostel**, then **Single/Twin Bed** | 3 photos, 10% Premium discount | Room page |
| Open **Mai House**, then each room | 1 photo, and no photos | Room page, no photos |
| Request a booking for **Harborview Hostel**, **Single/Twin Bed** | `201` DRAFT, held for 15 minutes | Price held |
| Request a booking for **Bondi Coast Suites** (Sydney), **Double Bed** | `409 INSUFFICIENT_AVAILABILITY` | Rooms gone |
| My bookings: cancel **Harborview Hostel** | `202 REQUESTED` | Cancellation requested |
| …then open Search and come back | `cancellationStatus: "REQUESTED"` | Still "Cancellation requested" (until the page is reloaded) |
| My bookings: cancel **Yarra Laneway Inn** | `409 CANCELLATION_WINDOW_CLOSED` | Stay has started |

- **Sign in first** to see ratings and reviews: `liv.parker@example.com` with the password `Str0ng!pass`. The other mock accounts are in
  `mocks/handlers/auth.js`.
- **Circular Quay Hotel** answers `COMMENTS_CHANGED` every time after its first 40 reviews, so it never shows more than 40 of
  its 175. Use **Harborview Hostel** to page through all reviews. The case is in `provider.js`.
- The search mock applies the filter rule in §3.1, but not PP's scoring.
- **The mock rooms have no dates:** "rooms left" is a fixed number, the same for every stay. Only the order of the two dates
  is checked. The real PP counts the rooms free on the chosen nights, so this number will change with the dates.
- `GET /orders/{orderId}` is shared with #43: the booking mock answers only for its own bookings, and every other id
  goes to the payment mock. In `mocks/handlers.js`, keep `bookingHandlers` **before** `paymentHandlers`.
- The search and room list mocks share one set of rules (`searchRules.js`), so a card and its provider page agree.
- The room list mock also sends a `description`, which is not in the contract (§7, question 4). Photos, discounts and
  descriptions are in `roomData.js`.

Tests: `search.test.js` and `provider.test.js` check the mocks against the contract. `searchService.test.js`,
`SearchResults.test.jsx`, `ProviderDetails.test.jsx`, `RoomDetails.test.jsx`, `BookingPanel.test.jsx` and `BookingTable.test.jsx` cover the calls
and the states above.

---

## 7. Differences from the wireframe, and open questions

**Differences from the wireframe**
- **Check-in and check-out in the search bar.** The contract sends the stay dates with every search, and "rooms left"
  depends on them, but the wireframe has no field for them. Confirmed by Edward (PR #61).
- **Provider type filter.** Added because the contract has `providerTypes`. Confirmed by Edward (PR #61).
- **View on every booking.** The wireframe has no **View** on Not Reviewed and reviewed bookings. Customers may want to
  look up any earlier booking, for example a cancelled one to book again.
- **Service filter:** four services: free WiFi, kitchen, washing machine and pets allowed. Team 11 supports only these.
- **Feedback options.** The labels are the contract's 18 options, so some texts differ from the wireframe. Every option that
  a customer chose is shown with its count and percentage, e.g. "77 (60%)", not only two (CP-RATING-M03, team notes).
- **Premium discount** on the room page: not on the wireframe, but the contract sends it and `CP-frontend-container.md` asks
  for it.
- **Provider page order** (#145): rooms first, the ratings in a side panel, and only the top 3 feedback options per group
  until **See all feedback**. The wireframe stacks header, statistics, rooms and reviews, which made four boxes that looked alike.
- **All reviews** opens as a window, like Booking details, so the customer stays on the provider page.

**Questions**

| # | Question | Why it matters |
|---|---|---|
| 1 | Is it fine that the link carries the whole search? (built this way, §3.2) | The room list requires `cityId`. **Yes**, confirmed by Edward (PR #61) |
| 2 | Can guests see the rating statistics? | **No** (PR #49): guests see the rooms and "Sign in to see ratings" (§3.2) |
| 3 | Can the room list also return the provider's name, logo and type? | Today they come from the search page, so a shared link has no name (§3.2) |
| 4 | Where does the room description come from? | It is on the wireframe, not in the contract. The page shows it only when the answer has a `description` |
| 5 | How do we reach rooms after the first 20? | The room list accepts `cursor` but returns no `nextCursor`, and there is no call for one room |
| 6 | Can `GET /orders/{orderId}` return `adults` and `children`? | The details modal on the wireframe shows the guests. The row is hidden until the backend sends them |
| 7 | Are lists in the query string comma separated (`roomTypes=BUNK,DOUBLE`)? | **Yes**: the contract accepts commas, and also a repeated name |
| 8 | Does `comments` also contain reviews with stars but no text? | If not, the window can stop at, for example, "Showing 100 of 128 reviews" |

---

## 8. Review changes, built in #89

Decided in the reviews of PR #61 and PR #52. PR #61 only wrote them down; the code is in card #89. The tables show each
file before and after.

All paths start from `frontend/src/`.

### 8.1 Guests and ratings (§3.2, §5)

| File | Before | After |
|---|---|---|
| `modules/provider/ui/ProviderDetails.jsx` | Always loads the ratings | Reads `isSignedIn` from `useSession()` and gives it to the hook. A guest gets the sign-in prompt and no reviews box |
| `modules/provider/hooks/useProviderRatings.js` | The effect calls `getRatings` for everyone | No call while the customer is not signed in; the call starts after signing in |
| `modules/provider/ui/rating-grid/RatingGrid.jsx` | Shows loading, error, "No ratings yet" or the numbers | Also shows "Sign in to see ratings" with a link to `/login` |

The link sends `state: { from: location.pathname + location.search }`, the same as `handleRequest` in `BookingPanel.jsx`.
`LoginForm.jsx` already goes back to `from`.

### 8.2 Booking draft (§4.1)

| File | Before | After |
|---|---|---|
| `modules/booking/ui/BookingPanel.jsx` | Calls `useBookingQuote({ providerId, roomId, values })` | Also passes `roomLink: location.pathname + location.search`; `location` is already there |
| `modules/booking/hooks/useBookingQuote.js` | `setDraft` saves the order and the stay | Also saves `roomLink` |
| `shared/state/bookingDraftStore.js` | `setDraft` saved any object; a comment listed 5 fields | `setDraft` names all fields of the table in §4.1 and saves only those, so a misspelled field can't slip in. Found while building #89 |

### 8.3 Shared `RatingLabel` (§2.5)

| File | Before | After |
|---|---|---|
| `shared/ui/RatingLabel/RatingLabel.jsx` (new), `shared/ui/index.js` | – | "4.6 / 5", or "No ratings yet" for `null`. The #46 pages will use the same one |
| `modules/provider/ui/provider-header/ProviderHeader.jsx` | Own function `ratingText`: "Rating: 4.6 / 5 (128 reviews)" | `RatingLabel`; the number of reviews stays next to it |
| `modules/search/ui/provider-results/ProviderCard.jsx` | Own text in a `Label`: "Rating: 4.6 / 5" | `RatingLabel` |

### 8.4 Message when the reviews changed (§3.2, §5)

| File | Before | After |
|---|---|---|
| `modules/provider/hooks/useProviderRatings.js` | `loadMoreReviews` starts again on `COMMENTS_CHANGED` without a message | Also returns that the reviews changed, until the next **Load more reviews** or until the window closes |
| `modules/provider/ui/ProviderDetails.jsx`, `provider-reviews/ReviewList.jsx` | – | Pass it on to `AllReviews` |
| `modules/provider/ui/provider-reviews/AllReviews.jsx` | Shows only the list or an error | Shows "The reviews have changed. Showing the newest ones." above the list |

### 8.5 Folder name

`modules/booking/ui/my-booking/` is now `my-bookings/` (team notes, 15 Dec). Only the import in
`modules/booking/ui/BookingTable.jsx` changed with it.

### 8.6 Tests and mocks

| File | Change |
|---|---|
| `modules/provider/ui/ProviderDetails.test.jsx` | Signs in before every test. New: a guest sees the prompt and `rating-stats` is not called; the ratings load after signing in and disappear when the session ends. "starts again from the first 20…" also expects the message, until the next load |
| `modules/booking/ui/BookingPanel.test.jsx` | "requests the quote, … saves the draft…" also expects `roomLink`, and a value in every field |
| `modules/search/ui/SearchResults.test.jsx`, `ProviderDetails.test.jsx` | The expected rating text follows `RatingLabel` |
| `mocks/handlers/provider.js` | New case: **Circular Quay Hotel** answers `COMMENTS_CHANGED` after 40 reviews (§6) |
