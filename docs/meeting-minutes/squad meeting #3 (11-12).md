# Squad Meeting #3 — 11 Dec 2026 (Fri)

**Type:** Squad meeting between the two portals — Team 12 (Customer Portal) + Team 11 (Provider Portal)
**Title in the shared minutes:** "Squad Meeting 2 Minutes — PP-CP Search, Reviews and Event Notifications" (Team 11 numbers its squad meetings separately; this is our third)
**Time and place:** 11:30, in person, Room 1.3.006
**Present:** Team 12: Huỳnh Ngọc Tài · Nguyen Vo Truong Toan (Edward) · Team 11: Nguyen Trong Bach · Ngo Hoang Viet · Ly Chi Hung · Do Phan Viet Anh · Tran Vu Nhat Tin
**Absent:** Team 12: Trương Kiếm Minh · Kim Nhật Anh
**Logged by:** Team 11 (shared minutes, finalised 12 Dec); copied here by Huỳnh Ngọc Tài

**Objective:** agree on search requests, review ownership and event recommendations across the two portals, how failed requests are resent, and how each portal recognises the other.

## Discussion

### From search to quote
1. The customer enters the search criteria and CP sends them to PP: city, keyword, filters, and check-in and check-out dates. No room count is sent.
2. PP returns the matching providers and their rooms, with how many rooms are free on every night of the stay.
3. The customer picks a room and enters the number of rooms and the number of adults and children.
4. CP sends these with the room, the provider and the dates in the quote request, and PP returns the quoted price. PP checks availability again at this point and when the booking request arrives.

### Search requests
- CP sends the search criteria to PP. Both a search and a request for one provider's rooms require a `cityId`, e.g. `cityId = "VN-HCM"` (agreed format: `VN-HCM`, `VN-VTR`, `AU-SYD`, `AU-MEL`), and may include the keyword "single bed free wifi".
- Optional filters: `providerTypes = ["HOMESTAY"]`, `roomTypes = ["SINGLE_TWIN"]`, `amenities = ["FREE_WIFI"]`.
- Check-in and check-out are dates only (no time), e.g. `checkIn = "2027-01-15"`, `checkOut = "2027-01-18"`. Search carries no room count; the room count and number of guests are sent in the quote request. With the dates, PP keeps only rooms free on every night of the stay and returns how many are left. PP checks availability again at the quote and booking requests, so a number shown in search never causes a double booking.
- For another page, CP sends the cursor from the last reply and a `pageSize` of 20. To list one provider's rooms, CP adds `providerId` to the same search fields.

### How PP finds matching rooms
- PP searches active listings in the selected city and checks availability for each night of the stay.
- The keyword comes from CP's search bar; room types, services and provider types come from CP's filters. **City and provider type always narrow** the results; a provider type counts whether it is picked as a filter or typed in the keyword. **Keyword words, room types and services combine with OR:** a room matching any of them is kept. Each room scores one point per item it matches; providers are ordered by their best room's score, then by name. **CP shows the results in PP's order without re-sorting**, so pages never repeat or skip a provider.
- PP's data: Branch identifies the city; Provider Summary gives name, type and logo; Room Listing gives room name, type, price and status; Room Amenity gives the services; Room Inventory gives the total quantity; Room Night Reservation shows how many rooms are booked each night; Search Term maps words to codes (e.g. "wifi" → `FREE_WIFI`).

### Review scope
CP uses `providerId` to select the review shard. A review covers the provider as a whole and carries no branch reference. PP's booking details do not include a branch, and rating requests identify providers by `providerId` only.

### Event notifications
- CP decides when a notification is due: at once if the event is under way or starts within two months; otherwise on the date two months before the event starts. PP publishes to CP's topic as soon as it receives the request.
- Example: for an event starting on 12 April 2027, the notification is due on 11 February 2027, and CP sends the request on that date.
- PP ranks up to two providers and shows each provider's lowest base rate. Premium discounts are checked at booking, when membership and packages may have changed.

### Resends and partner identification
- If no reply arrives within **5 seconds**, the sender resends up to **3 times**, waiting **1, 3 and 9 seconds** between tries. A resend keeps the same `messageId` and `correlationId`, and the receiver returns its stored reply instead of doing the work twice. After the last resend, the sender reports the partner as unavailable and ignores late replies. Event requests are kept and retried later so no notification is lost.
- On Kafka, PP creates a username and password for CP, sent over TLS. Each team can write only to its own request topics and read only its own reply topics.

## Decisions

| Topic | Agreement | Application |
|---|---|---|
| Room types | `BUNK`, `SINGLE_TWIN`, `DOUBLE` | CP uses these codes in `roomTypes`; PP matches them against active room listings. |
| Services | `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`, `PRIVATE_BATHROOM`, `AIR_CONDITIONING`, `DISABLED_FACILITIES` | Both portals use these seven codes for the amenities filter and room services. |
| Provider types | `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY` | CP uses these codes in `providerTypes`; PP checks the provider's type in Provider Summary. |
| Reviews | CP uses `providerId` as the review shard key. Reviews cover the provider as a whole. | No branch reference; all branches of a provider share its rating. PP's booking details carry no branch. Rating requests identify providers by `providerId` only. |
| Notification timing | Due at once if the event is under way or starts within two months; otherwise two months before it starts. CP sends the request when due; PP publishes immediately to CP's topic. | CP sends at once for immediate notifications and on the due date for scheduled ones (e.g. 11 Feb 2027). CP keeps the events and favourites; PP stores no copies. |
| Ranking | Highest Overall rating, then most reviews, then provider name (alphabetical). | If fewer than two providers have ratings, unrated providers fill the remaining places, labelled "no ratings yet". |
| Empty results | PP publishes an empty list when the city has no providers. | CP can still send the event notification without recommendations. |
| Nightly price | The lowest undiscounted nightly rate per recommended provider, with that room's name and type. | Premium eligibility and discounts are checked at booking, as membership or the package may have changed. |
| Stay dates | CP sends check-in and check-out for searches and room lists. Search carries no room count; the room count and guests go in the quote. | `YYYY-MM-DD`, no time. Check-in not before today in the city's time zone, check-out after check-in, at most 30 nights. PP returns only rooms free every night, with the number left. |
| Search request fields | `cityId` (required), `keyword`, `providerTypes`, `roomTypes`, `amenities`, `checkIn`, `checkOut`, `cursor`, `pageSize` (20) | A room list for one provider takes the same fields plus `providerId`. |
| Combining filters | City and provider type narrow; keyword, room types and services combine with OR and are scored. | Providers ordered by best room score, then name. CP keeps PP's order. |
| Code lists | New codes may be added later; existing codes are never renamed or removed. | Messages carry the codes; each portal shows its own labels. |
| Resends | 5-second wait, then up to 3 resends after 1, 3 and 9 seconds, same `messageId` and `correlationId`. | Repeats return the stored reply. After the last resend the partner is reported unavailable; event requests are kept and retried. |
| Kafka access | PP creates CP's Kafka username and password and sends them to CP. | Over TLS. Each team writes only to its request topics and reads only its reply topics. |
| Search to quote | The room count and the number of adults and children are sent in the quote request, after the customer picks a room. | PP returns the quoted price and checks availability again at quote and at booking. |

## Action items

| Action | Owner | Due | Status |
|---|---|---|---|
| Use the agreed fields and codes in search and room-list requests | CP and PP | 12 Dec | Request fields and codes agreed |
| Route reviews by `providerId` and keep them at provider level | CP | 13 Dec | Review scope agreed |
| Request event recommendations when each notification is due | CP | 13 Dec | Immediate and scheduled behaviour agreed |
| Publish the ranked recommendations or an empty list to CP's topic | PP | 12 Dec | Ranking and pricing agreed |
| Update both API contracts with the agreed fields, codes, filter rule, resends and Kafka access | CP and PP | 13 Dec | Open (CP side: see follow-up) |
| Create CP's Kafka username, password and topic permissions, and send them to CP | PP | when the shared Kafka is set up | Open |
| Agree the REST partner credential (token or key) | CP and PP | next squad meeting | Open |

## Follow-up (what Team 12 did after the meeting)

| Item | What we did | When |
|---|---|---|
| CP contract update | External, Internal and combined contracts, the CP–PP agreement record, data dictionary and backend walkthrough updated: search fields, codes, filter rule, event ranking and price, ratings by `providerId`, resends, Kafka access (commit `5ad7c63`) | 11 Dec |
| Resend timing | The final minutes set the resend gaps to 1, 3 and 9 s (after the 5 s wait); our docs first said 2, 4 and 8 s and were corrected to match | 12 Dec |
| Team follow-ups | Field renames for the frontend (PR #47), codes, Kafka and resend notes for #36/#38/#40 recorded in [`docs/team-notes.md`](../team-notes.md) | 12 Dec |
| Kafka credentials | Waiting for PP; linked to #38 (where Kafka runs) | open |

_Not in the shared minutes: a sign-off from each attendee._
