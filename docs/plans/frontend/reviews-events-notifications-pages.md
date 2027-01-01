# Reviews, events and notifications pages — components and API calls (#46)

**Card:** #46 · **Owner:** Ngọc Tài · **Assignee:** Nhật Anh · **Reviewer:** Edward (frontend), Ngọc Tài (lead)
**Sources:** FE container (`docs/diagram/m1_diagram/FE docs/CP-frontend-container.md`), API contract with the changes of PR #59
(Internal 5b, 6a, 9a, 9a.1; External 5c, 6), team notes (13 Dec), wireframes §05 Notifications, §08 Reviews and
§09 Regional events (`docs/ui-ux/sections/`).
**Mocks:** `reviews.js`, `events.js` and `notifications.js` in `frontend/src/mocks/handlers/`.

This is the plan the pages are built from in Sprint 3. Each page lists its components by layer, the API calls it
makes, what it reads or writes in Shared state, and the states the wireframe shows.

**In other documents:**
- Hotel ratings and "All reviews" (§08 frame 1): the Provider module, card #45, PR #61
  (`docs/plans/frontend/search-booking-pages.md` §3.2).
- The header around the bell: card #44, PR #56 (`docs/plans/frontend/account-pages-layout.md` §2).

---

## 1. Pages at a glance

| Page (`src/pages/`) | Route | Composes | Wireframe | API calls |
|---|---|---|---|---|
| **ReviewsPage** | `/reviews` | `MyReviews` (Rating) | §08: list, empty list, delete window | `GET /reviews/me`, `DELETE /reviews/{reviewId}`, `GET /bookings/me` |
| **ReviewFormPage** *(new)* | `/reviews/new?bookingRef=…` | `ReviewForm` (Rating), create mode | §08: write a review | `GET /bookings/me`, `POST /reviews` |
| **ReviewFormPage** *(new)* | `/reviews/:reviewId/edit` | `ReviewForm` (Rating), edit mode | §08: edit review | `GET /reviews/me`, `GET /bookings/me`, `PUT /reviews/{reviewId}` |
| **EventsPage** | `/events` | `EventList` (Event) | §09: list, upgrade message | `GET /events`, `GET /events/favorites`, `GET /cities`, `POST` / `DELETE /events/{eventId}/favorite` |
| **EventDetailPage** *(new)* | `/events/:eventId` | `EventDetails` (Event) | §09: event details | `GET /cities`, `POST` / `DELETE /events/{eventId}/favorite` |
| **NotificationsPage** | `/notifications` | `NotificationList` (Notification) | §05 | `GET /notifications`, `POST /notifications/{notificationId}/read`, `GET /subscriptions/me`, `GET /cities` |
| *(every page)* | — | `NotificationBell`, `NotificationToasts` (Notification), in `AppLayout` | §09: live message | `GET /notifications`, `WS /ws/notifications` |

- All these pages need a signed-in customer (`RequireSignedIn`). `/events` is inside that guard since card #137.
- The *(new)* routes are in `routes.js` and `routeConfig.jsx` since card #137, with the pages.
- **Write review** in My bookings (#45) opens `/reviews/new?bookingRef=…` for that booking.

---

## 2. Components

### 2.1 Rating module (exports `MyReviews`, `ReviewForm`)

| Layer | Component | Does | Used by |
|---|---|---|---|
| UI | **MyReviews** | The customer's reviews, **Load more**, the empty list | ReviewsPage |
| UI | **ReviewCard** | Hotel, stay dates, overall stars, comment, **Edit**, **Delete** | MyReviews |
| UI | **DeleteReviewDialog** | "Delete this review? It will be archived and removed from public lists." | MyReviews |
| UI | **ReviewForm** | Create and edit: loads the stay or the review, then opens the fields. Props: `bookingRef` or `reviewId` | ReviewFormPage |
| UI | **ReviewFields** | The fields, **Submit review** and **Cancel** | ReviewForm |
| UI | **CategoryRating** | One category: stars, then its two feedback options | ReviewFields (×3) |
| UI | **StarInput** | 1 to 5 stars, as radio buttons so the keyboard works too | ReviewFields, CategoryRating |
| UI | **SaveProblem** | Why the review can't be written or saved, and the button to continue (§3.5) | ReviewForm, ReviewFields |
| Hook | **useMyReviews** | Loads the pages, adds hotel and dates (§3.1) | MyReviews |
| Hook | **useDeleteReview** | Deletes one review | DeleteReviewDialog |
| Hook | **useReviewSource** | Finds the stay to review (§3.3) or the review to edit (§3.4) | ReviewForm |
| Hook | **useReviewForm** | Form values, messages at the fields, word count | ReviewFields |
| Hook | **useSaveReview** | Sends the review and turns errors into messages (§3.5) | ReviewFields |
| Service | **reviewService** | The four review calls and `GET /bookings/me` | the hooks above |
| Functions | **reviewRules** | The form rules (§3.2) | useReviewForm, ReviewFields, CategoryRating |
| Functions | **stay** | The hotel and dates of a booking | useMyReviews, useReviewSource |
| Constant | **CATEGORIES** | The 18 codes and labels, by category and star group (External contract §6) | useReviewForm, reviewRules, ReviewFields |

### 2.2 Event module (exports `EventList`, `EventDetails`)

| Layer | Component | Does | Used by |
|---|---|---|---|
| UI | **EventList** | Puts the page together: the filters, the cards, **Load more** | EventsPage |
| UI | **EventFilters** | **All** / **Favourites**, city and date | EventList |
| UI | **EventCard** | Dates, city, name, "Cancelled" label, favourite button; the name opens the details | EventList |
| UI | **EventDetails** | Dates, location, description, favourite button, **Search stays in [city]** | EventDetailPage |
| UI | **FavoriteButton** | **Favourite** / **Favourited**, with its own error message | EventCard, EventDetails |
| UI | **UpgradePrompt** | "Upgrade to Premium to view events" + a link to `/premium` | EventList, EventDetails |
| Hook | **useEvents** | Loads events or favourites; reports `403 PREMIUM_REQUIRED` (§4.3) | EventList |
| Hook | **useEventFilters** | Keeps the filters in the page's link (§4.1) | EventList |
| Hook | **useFavorite** | Adds or removes one favourite | FavoriteButton |
| Service | **eventService** | The event calls | useEvents, useFavorite |

### 2.3 Notification module (exports `NotificationList`, `NotificationBell`, `NotificationToasts`)

| Layer | Component | Does | Used by |
|---|---|---|---|
| UI | **NotificationList** | Puts the page together: **All** / **Unread** (in the page's link), the notices, **Load more** | NotificationsPage |
| UI | **NotificationCard** | Label (Booking, Event, Membership), time, text, link, **Mark as read** with its own error message | NotificationList |
| UI | **EventSuggestion** | Date and place, up to 2 hotels, search link | NotificationCard, NotificationToasts |
| UI | **NotificationBell** | The bell with the unread number; opens `/notifications` | `AppLayout` (#44) |
| UI | **NotificationToasts** | The live messages at the top right (§5.3) | `AppLayout` (#44) |
| Hook | **useNotifications** | Loads the list, page by page; **writes `notificationStore`** | NotificationList |
| Hook | **useMarkAsRead** | Marks one notice as read; **writes `notificationStore`** | NotificationCard |
| Hook | **useUnreadCount** | The number on the bell (§5.2); **writes `notificationStore`** | NotificationBell |
| Hook | **useLiveNotifications** | Opens the socket after sign in, puts live notices in the list (§5.3), closes it on sign out; **writes `notificationStore`** | NotificationToasts (mounted once) |
| Helper | **eventAccess** | The membership check, and whether a notice may be shown (§5.3); **writes `notificationStore`** | useNotifications, useLiveNotifications |
| Helper | **loadPage** | Loads one page of the inbox; leaves out its event notices if they were taken away meanwhile (§5.3) | useNotifications, useLiveNotifications |
| Helper | **onReturn** | Says when the customer comes back to the page: the tab is shown again, or the window gets the focus (§5.3) | useLiveNotifications, useUnreadCount |
| Service | **notificationService** | The two notification calls | the hooks above |

The connection itself is in `shared/socket/socketClient.js`. `AppLayout` gives `NotificationToasts`, and
`NotificationsPage` gives `NotificationList`, the function that reads the membership again (`onSync`), because a module
can't import another one.

### 2.4 Shared parts

- **Common UI:** `Button`, `Label`; `ErrorBox` comes with #45. New, because two modules need it: **`RatingLabel`**
  ("4.6 / 5", or "No ratings yet" for `null`).
- **Formatting:** `formatMoney` and `formatDateRange` come with #45. New:
  **`formatEventDates(startsAt, endsAt, timeZone)`**, and **`eventStayDates(event)`**, the stay for an event (§4.2).
  For notices: **`formatTimeAgo`** ("10 mins ago") and **`formatEventStart`** (§5.1).
- **Cities:** `useAllCities` (`shared/hooks/`) loads `GET /cities` for the Event, Notification and Search modules.
- **Provider types:** the codes and labels ("Motel/Hostel") are in `shared/config/providerTypes.js`.

| Store | Read by | Written by |
|---|---|---|
| `notificationStore` | NotificationBell, NotificationList, My bookings (#45) | Notification module |
| `membershipStore` | MembershipBadge (header). The event pages follow the backend's `403` instead (§4.3) | Membership module only (#43): useMembership, usePremiumStatus, useReloadMembership |
| `authStore` | useLiveNotifications (access token) | Auth module |

---

## 3. Reviews

### 3.1 My reviews — `/reviews`

```
GET /reviews/me?cursor=…
→ 200 { items: [{ reviewId, version, providerId, bookingRef, overall, comment,
                  subcategories: { service: { stars, feedbackOptions[] }, friendliness, room },
                  createdAt, updatedAt }], nextCursor, total }
```

- **Hotel name and stay dates** are on the wireframe but not in a review. `reviewService` also loads
  `GET /bookings/me`, and the hook matches the two by `bookingRef` (question 1). If that call fails, the reviews
  still show, without name and dates.
- **Load more** shows while there is a `nextCursor`. A page can have fewer than 20 reviews and still have a next one.
- **Delete** asks first, then sends `DELETE /reviews/{reviewId}` → `204`, and the row leaves the list. The booking is
  then "Not Reviewed" again, and the customer may write a new review for it (PR #52). A review that was already
  deleted somewhere else (`404 REVIEW_NOT_FOUND`) leaves the list too.

### 3.2 The review form

| Field | Rule |
|---|---|
| **Overall** | Required, 1–5. Its own score: never worked out from the categories, and it has no options |
| **Service**, **Friendliness**, **Room** | Required, 1–5 each: the database keeps exactly three category scores per review. The wireframe marks only Overall, so the form marks these too |
| **Feedback options** | 0, 1 or 2 per category, only from the group that matches its stars |
| **Comment** | Optional, up to 1,000 words, with a live count |

**Feedback options follow the stars** (team notes, 13 Dec):

| Stars | Group | Example for Service |
|---|---|---|
| none yet | — | no options |
| 1–2 | LOW | `SERVICE_LOW_1`, `SERVICE_LOW_2` |
| 3 | MID | `SERVICE_MID_1`, `SERVICE_MID_2` |
| 4–5 | HIGH | `SERVICE_HIGH_1`, `SERVICE_HIGH_2` |

- 4★ → 5★ is the same group: the ticks stay.
- 5★ → 2★ is another group: the options change and the ticks are cleared.

**Submit review** with something missing shows a message at each field and sends nothing. While the review is being saved, the
whole form is locked. After saving, the customer goes to `/reviews`, and the browser's Back button skips the form.
**Cancel** goes back to My bookings (write) or My reviews (edit).

### 3.3 Write a review — `/reviews/new?bookingRef=…`

The form finds the booking in `GET /bookings/me` (`notReviewed`) for the hotel name, dates and `providerId`.
If it is not there: "This booking can't be reviewed." + **Back to My bookings**.

```
POST /reviews
{ "providerId": "…", "bookingRef": "…", "overall": 4, "comment": "…" | null,
  "subcategories": { "service":      { "stars": 4, "feedbackOptions": ["SERVICE_HIGH_2"] },
                     "friendliness": { "stars": 5, "feedbackOptions": [] },
                     "room":         { "stars": 3, "feedbackOptions": ["ROOM_MID_1"] } } }
→ 201 Review (version 1)
```

### 3.4 Edit a review — `/reviews/:reviewId/edit`

There is no call for one review, so the form goes through `GET /reviews/me` (with `cursor`) until it finds it. It always
asks the backend: a copy passed along by the list could be an old version, and saving that gives a conflict. The hotel
and dates come from `GET /bookings/me`; if that call fails, the form opens without them. It sends the `version` it read:

```
PUT /reviews/{reviewId}
{ "version": 1, "overall": 5, "comment": "…", "subcategories": { all three } }
→ 200 Review (version + 1)
```

### 3.5 Errors

When saving fails, the form keeps what the customer typed.

| Error | Shown as |
|---|---|
| `400 VALIDATION_FAILED` | A message next to the field named in `details`. Not a field of the form: as in the last row |
| `403 REVIEW_NOT_ELIGIBLE` | `STAY_NOT_STARTED`: "You can review this stay from your check-in day." · `BOOKING_CANCELLED`: "This booking was cancelled, so it can't be reviewed." · others: "This booking can't be reviewed." All with **Back to My bookings** |
| `404 NOT_FOUND` (booking not known) | "This booking can't be reviewed." + **Back to My bookings** |
| `409 REVIEW_EXISTS` | "You have already reviewed this stay." + **Go to My reviews** |
| `409 VERSION_CONFLICT` | "This review was changed somewhere else." + **Load the latest version**. The customer's text stays until they press it |
| `404 REVIEW_NOT_FOUND` (question 5) | "This review no longer exists." + **Back to My reviews** |
| `502 REVIEW_ELIGIBILITY_UNAVAILABLE`, `504 PARTNER_TIMEOUT` | "We can't check your booking right now. Please try again." **Submit review** sends it again |
| `NETWORK_ERROR`, other errors | The message. **Submit review** sends it again. While the form is loading: the message + **Try again** |

---

## 4. Events (Premium only)

### 4.1 Event list — `/events`

```
GET /events?cityId=&from=&cursor=       all published events
GET /events/favorites?cursor=           only the customer's favourites (agreed in PR #57)
→ 200 { items: [{ eventId, version, name, cityId, timeZone, location, startsAt, endsAt,
                  description, status, isFavorite }], nextCursor, total }
→ 403 PREMIUM_REQUIRED
```

- **Dates are shown in the event's `timeZone`**, not the browser's. `2027-04-11T17:00:00Z` in `Asia/Ho_Chi_Minh` is
  12 April. An event that ends at exactly 00:00 city time ends on the day before.
- The **city name** comes from `GET /cities`, matched by `cityId`.
- The filter and the order are the backend's work; the page shows events in the order they arrive. `from` is a
  date-time compared with `endsAt`; without it, the backend uses the current time, so events that have started
  but not ended stay in the list and can be favourited (question 9, agreed in PR #64; #34 §5.3 is updated to match).
- **The filters are in the page's link** (`/events?cityId=AU-SYD&from=2027-05-01`, `/events?view=favorites`) and work at
  once, without a button. Under **Favourites**, city and date are hidden: that call has no filters.
- **The date** the customer picks means 00:00 of that day in their own time zone.
- **Cancelled events** still come back in **Favourites**. They show a "Cancelled" label and can be removed.

**Favourites:**

| Action | Call | Result |
|---|---|---|
| **Favourite** | `POST /events/{eventId}/favorite` → `201`, or `200` if it already was one | "Favourited" |
| **Favourited** | `DELETE /events/{eventId}/favorite` → `204` | "Favourite"; the event leaves the Favourites list |
| Event cancelled meanwhile | `404 EVENT_NOT_FOUND` | "This event is no longer available.", and the list reloads |

The button is off while the call runs, and changes only after the answer.

### 4.2 Event details — `/events/:eventId`

There is no call for one event. The list passes the event along when the customer opens it (the router's `state`),
together with the list's filters for the way back. The browser keeps both on a page reload. A link opened directly has
no event, so the page goes to `/events` (question 2).

**Search stays in [city]** opens `/search?cityId=…&checkIn=…&checkOut=…` with the days of the event: check-in on its
first day (today, if it has started), check-out on the day after its last day, at most 30 nights. A cancelled event
doesn't show this link.

### 4.3 Premium required

The backend checks Premium on every call; the browser only decides what to show.

1. A call answers `403 PREMIUM_REQUIRED`, for example because Premium ended while the tab was open.
2. The Event module calls its `onPremiumRequired` prop. The page connects this to the Membership module, which reloads
   `GET /subscriptions/me` and writes `membershipStore` (question 7). Its hook is `useReloadMembership`; if that call
   fails, the upgrade message still shows.
3. The page shows **UpgradePrompt** instead of the events.

A Standard customer who opens `/events` gets the same message.

The line under the title says "included with your Premium membership" only when the list has loaded. While it loads, after an
error and without Premium it says "Regional events are available with Premium." (#205). This is about the first page: if only
**Load more** fails, the events and the member line stay, with the error under the list.

---

## 5. Notifications

### 5.1 Inbox — `/notifications`

```
GET /notifications?unreadOnly=&cursor=      newest first
→ 200 { items: [{ notificationId, kind: "EVENT|BOOKING|SUBSCRIPTION", title, body, createdAt, readAt,
                  event, suggestions[], searchLink | booking | subscription }], nextCursor, total }
POST /notifications/{notificationId}/read
→ 204
```

| `kind` | Label | Extra content |
|---|---|---|
| `BOOKING` | Booking | Link to `/bookings` |
| `EVENT` | Event | Event, location, date, up to 2 hotels (logo, name, type, rating, price per night) and a link to `/search?cityId=…` (CP-EVENT-M03) |
| `SUBSCRIPTION` | Membership | Link to `/premium` |

- **All / Unread** is in the page's link (`/notifications?view=unread`). There are 20 notices per page.
- **No hotels** (`suggestions: []`): only the event and the search link. **No rating** (`overallRating: null`): "No
  ratings yet".
- **Membership:** each time the first page is loaded, the page also reads `GET /subscriptions/me`. If that fails, the
  other notices still show, without the event notices (§5.3).
- **Mark as read** is for one notice, and changes it after the `204`. Under **Unread** the notice then leaves the list. If
  the call fails, the message is on that notice. Nothing else marks a notice as read: not opening the page, not
  following its link, not seeing a live message.
- **The notice is gone** (`404 NOTIFICATION_NOT_FOUND`, for example an event notice after Premium has ended): "This
  notification is no longer available.", and the list loads again.
- **Time:** "10 mins ago", "Yesterday"; from 7 days on, the date.
- **The event's date** is the day in its city, with the time zone from `GET /cities` (question 6). If the city is not
  known, it is the time in UTC, marked "UTC".
- **The search link has only the city.** A notice has no `endsAt`, so the page can't fill in the stay dates as the event
  details do (§4.2). The hotels are not links: the hotel page needs stay dates too.
- **Empty:** "You have no notifications yet", or "No unread notifications" in the Unread tab.

### 5.2 The bell

The number is `total` of `GET /notifications?unreadOnly=true` (question 4). It goes up with each live notice and down
with each **Mark as read**. After both, the page also asks for the exact number. Only the newest answer counts, so an older
one never raises the number again.

The bell asks for it after sign in, when the inbox opens, and when the customer comes back to the page (§5.3). If the
call fails, the bell keeps the number it had. After a failed membership check it waits until a check works (§5.3).

### 5.3 Live messages (`useLiveNotifications`, contract 9a.1)

Built with card #130. The rules follow `docs/plans/security/42-websocket-plan.md` §5.

1. After sign in, open `/ws/notifications` and send `{ "type": "auth", "accessToken": "…" }` as the first message.
   The token is never in the URL. Guests and admins get no connection.
2. Wait for `{ "type": "auth.ok" }`. Then load `GET /notifications`, the unread number and the membership. Live notices
   that arrive meanwhile wait (at most the 100 newest).
3. When the list and the membership are in: add the list first, then the waiting notices. From then on, each
   `{ "type": "notification.created", "notification": { … } }` goes into the list and is shown as a toast at once.
   Answer `{ "type": "ping" }` with `{ "type": "pong" }`.

**Two sources, one list.** Notices come from the inbox (we ask) and from the socket (the server sends). Both are matched
by `notificationId`: no notice shows twice, and the newest is on top, also when a live
notice arrives late.
- A notice we know as read stays read, also when an older answer or a live notice still says unread.
- If the list is asked for again before it is in, only the newest answer counts, and the live notices keep waiting for it.
- If the list can't be loaded, the waiting notices are shown without it, so none is lost.

**Event notices need a confirmed Premium.** They are only added and shown when the last membership check worked and says
Premium. This is checked when a notice goes into the list, not when it arrives. When several membership answers are on
their way, an older one never replaces a newer one. When a newer check has failed, the answer of an older one isn't saved
either, so the header doesn't change.
- The check runs after connecting, on return to the page, each time the inbox loads its first page, and every 60 seconds
  while Premium is active and the tab is visible.
- When Premium ends or a check fails, the event notices that still wait are thrown away too, also if Premium starts again
  before the list is in. A fresh list can bring them back.
- A list that was asked for before that moment never brings them back, also when it waited for the membership answer. This
  is checked when the list goes into the store. Event notices from a newer list stay.
- If a newer check has said Premium again by then, the live connection asks for its list once more, so the event notices
  aren't missing. Live notices don't wait for it. The timer itself never asks for the list.
- An open inbox tab is loaded once more, from its first page, in two cases: a check works again after a failed one, with or
  without Premium, or Premium starts while the checks work. This also counts while the tab is still loading: the answer
  that is on its way is dropped then. The same goes for an older page: **Load more** brings it.

**The toast** shows the label, title, text and link. An event toast also shows the hotels with their rating.
- It closes after 8 s, with **Close**, or when its link is followed. It stays while the mouse or the keyboard focus is on
  it; after that, the 8 s start again.
- At most 3 show at once, on a phone only the newest.
- Each notice gives one toast. If the server sends it a second time, the bell doesn't go up again. Notices missed while
  offline are in the list, without a toast.

| When | Then |
|---|---|
| Connection lost, or any close code not in this table (e.g. `1011`, `4410`) | Connect again after 1, 2, 4, 8, 16, then every 30 s, each a little shorter at random. Then repeat steps 1 and 2 |
| No internet | Wait, and connect as soon as it is back |
| The connection lived for 60 s after `auth.ok` | The next wait starts at 1 s again, and the token may be renewed again |
| The customer comes back to the page: the tab is shown again, or the window gets the focus (two windows side by side) | Reload the newest notices, the unread number and the membership. Switching tabs fires both events: they count as one return |
| A booking notice comes in, live or with a reload | My bookings loads again. Open booking details load again when the notice is about that booking |
| Every 60 s, while the tab is visible and the customer has Premium | Check only the membership, not the list. A list that is still loading doesn't hold the check back; only a membership check that is still running does. A check without an answer after 10 s has failed, and a later answer is ignored and not saved, so the header and the bell stay as they are. After a failed check this pauses until a check works again: after connecting, on return to the page, or when the inbox opens |
| Closed with `4401` (token expired or not valid) | Get a new token **once** and connect again. If another request already renewed it, use that one. If the service is busy (`429`, `503`), never ask again by ourselves (contract §2): wait until another request gets a new token, then connect. Only a request that the customer sends by hand (**Try again**, **Save**) may ask the busy service again, after `429` once `Retry-After` is over; the live connection itself never does (`refreshNow` in `session.js`, for all requests). Until then the membership can't be checked, so it counts as a failed check |
| `4401` again before the 60 s | Stop until the next sign in or page load. The inbox and the bell still work |
| Closed with `4403` (wrong role), `1008` or `1009` (message not allowed) | Stop |
| Premium ended | Take the event notices, the event toasts and the old unread number away, and ask for the unread number |
| The membership check failed | Take the same away, but don't ask for the unread number until a check works: it would still count the hidden event notices. An unread number that was asked for before that moment is dropped too. A new booking notice still shows and adds 1 to the bell. Until a check works, the bell counts only these new notices: reading an older one doesn't lower it. That number stays, also when another check fails or Premium ends before a check works again. The event notices and the number come back with the next check that works; an open inbox tab is then loaded once more, from its first page |
| Sign out, or another account | Close the socket and the toasts, clear the store, ignore late answers from the old session. An open inbox starts again from the first page of the new customer |

**Safety:** comments, event texts and notices come from users or partners. They are shown as plain text, never as HTML
(no `dangerouslySetInnerHTML`). `searchLink` is not followed as received: the page builds `/search?cityId=…` from
`event.cityId`.

---

## 6. Mock responses (MSW)

Turn on with `VITE_USE_MOCKS=true`. The mock data is kept in memory, so a page reload starts again. Only the event
favourites are kept in the browser tab, like the mock Premium purchase: a new tab starts again.

**Reviews** start with one review, `mock-review-1`. The booking numbers are the ones in the mock bookings of #45.

| `bookingRef` in `POST /reviews` | Answer |
|---|---|
| `bkg_mock_0003`, `bkg_mock_0004` | 201 |
| `bkg_mock_0006` | 409 `REVIEW_EXISTS`, until `mock-review-1` is deleted |
| `bkg_mock_0001` | 403 `REVIEW_NOT_ELIGIBLE`, `STAY_NOT_STARTED` |
| `bkg_mock_0005` | 403 `REVIEW_NOT_ELIGIBLE`, `BOOKING_CANCELLED` |

Missing stars, an option from the wrong group or more than 1,000 words → 400. An old `version` in `PUT` → 409
`VERSION_CONFLICT`. An unknown review → 404.

**Events** need Premium: the mock customer starts as Standard, and buying Premium on the site opens them. In a test,
`setMockPremium(true)` or `setMockPremium(false)` sets it. Without Premium, the Premium-only calls answer 403
`PREMIUM_REQUIRED`, and the event notices are hidden from the inbox and the unread number. An unknown event → 404
`EVENT_NOT_FOUND`.

**Notifications** start with one notice of each kind, two of them unread. A Standard customer sees one unread, because
the event notice needs Premium. The mock socket answers `auth` with `auth.ok`, then sends one live booking notice
(only the first time, not on every reconnect). A wrong first message closes the socket with `4401`. An unknown notice
→ 404 `NOTIFICATION_NOT_FOUND`.

Tests: `reviews.test.js`, `events.test.js` and `notifications.test.js` check the mocks against the contract.

---

## 7. Decisions and open questions

**Decided**
- **Membership after `403 PREMIUM_REQUIRED`:** reload it, then show the upgrade message (PR #57).
- **Live notices:** wait for `auth.ok`, then load the list and merge (PR #51).
- **No reload of the list every 60 seconds** in the first version: it reloads on reconnect and on return to the page.
  Only the *membership* is checked every 60 seconds, for Premium customers (contract §9a.1; card #130, 27 Dec).

**Differences from the wireframe or the team notes**
- **Wireframe fixes carried to Milestone 2** (review on card #20), all included here:
  - on Edit review, the three category scores can be changed, not only read;
  - the empty My reviews list says "Stays you can review appear in Not Reviewed under My bookings.", not "Completed
    stays": reviewing starts on the first stay day;
  - suggested hotels show their logo and type;
  - the toast shows their rating too, not only the price.
- **Feedback options:** the wireframe has older texts (e.g. "Beds are okay"). The form uses the 18 agreed labels.
- **Field name:** the team notes write `feedback`, the contract `feedbackOptions`. The contract is used.
- **All / Favourites on the event list** is not on the wireframe. It is the place for `GET /events/favorites`.
- **Event details:** the way back to the list is a link in the page, not in the header, so it can keep the filters.
- **Favourite button:** the words "Favourite" and "Favourited", without the heart icon.
- **Event dates** are written "Dec 4 – Dec 6, 2026", as on the other pages, not "4–6 Dec 2026".

**Open questions.** None of them blocks this card; the mocks follow the proposals. Questions 1, 2, 7, 8 and 9 were
answered in the review of PR #64 (15 Dec), 3, 4, 5 and 6 by the contract.

| # | Question | Ask | Proposal | Answer |
|---|---|---|---|---|
| 1 | Where do the hotel name and stay dates of a review come from? | Ngọc Tài | `GET /bookings/me`, matched by `bookingRef`. No contract change | **Agreed** (Tài): `GET /bookings/me` is not paged, so one call gives every booking |
| 2 | Is there a call for one event? | Ngọc Tài | Not needed: reuse the event from the list | **Agreed** (Tài) |
| 3 | Where is the reason in `403 REVIEW_NOT_ELIGIBLE`? The contract says only "+ PP's reason" | Kiếm Minh | `details: [{ field: "bookingRef", issue: "STAY_NOT_STARTED" }]` | In the contract as proposed (Internal 6a) |
| 4 | Which call gives the unread number? | Kiếm Minh | `total` with `unreadOnly=true`, as in the #35 document (PR #62) | In the contract as proposed (Internal 9) |
| 5 | Which error for an unknown review, or another customer's? | Kiếm Minh | `404 REVIEW_NOT_FOUND` for both | In the contract as proposed (Internal 6a) |
| 6 | An event notice has no `timeZone`. How do we show its date in city time? | Kiếm Minh | Take it from `GET /cities` by `cityId` | Built as proposed |
| 7 | The Event module may not import Membership. How does it reload the membership? | Edward, Ngọc Tài | The page connects them with a prop (§4.3) | **Agreed** (Edward): Membership exports a small reload hook |
| 8 | Where does a Standard customer see the upgrade message? PR #55 and the FE container use the `RequirePremium` guard, which sends them to `/premium`; wireframe §09 shows it on `/events` | Edward, Ngọc Tài | On `/events`, as in the wireframe, without the guard | **Agreed** (Edward): #43 drops its banner row |
| 9 | Should the list show events that have started but not ended? By PR #57 it starts from `startsAt` = now, so they are hidden and can't be favourited, but CP-EVENT-U03 also covers ongoing events | Edward, Ngọc Tài | Without `from`, list events whose `endsAt` is still ahead | **Agreed** (Edward): `from` compares with `endsAt` (§4.1) |
