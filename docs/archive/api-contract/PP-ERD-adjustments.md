# Suggested adjustments to the Provider Portal ERD

> **Archived 26 Dec 2026.** No longer kept up to date. The current contract starts at [docs/api-contract](../../api-contract/README.md).

**From:** Team 12 (Customer Portal) · **To:** Group 11 (Provider Portal) · **Date:** 2026-11-29
**Based on:** your "RoomScanner | Integrated ERD" draft and our agreed API (`CP-PP-Agreement.md`)

These are the changes that would make your ERD fully match what the two teams agreed for the API. Nothing here changes the agreement itself. If you'd rather do any of them differently, tell us.

---

## A. Must fix: fields the API needs that aren't stored yet

**A1. Quote: add `adults` and `children`.**
Our quote request (`POST /quotes`) sends `adults` and `children` next to `quantity`. The rule "number of rooms ≤ adults + children" has to be checked again when the booking request (`POST /bookings`) arrives with the same quote. Right now Quote only has dates, quantity and membershipTier.

**A2. Quote: confirm what "policy ID/version" means, and draw its link.**
- The quote response (`POST /quotes`) returns `discountPolicy { packageId, version }`, the Premium discount package applied and its version.
- Please make sure "policy ID/version" means exactly this, and draw the foreign key from Quote to Discount Package.
- We agreed that a quote that has already been paid keeps its price even if the receptionist changes the package later. So the quote has to remember which package version it used.

**A3. Booking Request: add the paid amount and payment time.**
- The booking request (`POST /bookings`) sends `payment { paymentRef, amount, paidAt }`. You store `paymentRef` but not the other two.
- Please add `paidAmount` (amount + currency) and `paidAt`, so you can:
  - check that the customer paid exactly the quote total before reserving (PP-MONEY-M01);
  - know how much to send back in a return payout when the booking is cancelled, or refused because the rooms sold out after payment (PP-MONEY-M02).

**A4. Return Payout: decide what `cpOrderId (unique)` means for retries.**
- We agreed that every change in payout status is reported to us through the booking-outcome call (`POST /booking-outcomes`), for example pending → failed → retried → succeeded.
- If `cpOrderId` stays unique (one payout row per order), a retry must **update the same row** with the new status and a new outcome version.
- If you'd rather keep each attempt as its own row, make it unique only for the current active payout and keep failed attempts as history.
- Either way works for us. An older "failed" update must just never overwrite a later "succeeded".

---

## B. Should fix: the Customer Portal side of your diagram

The CP half of your diagram doesn't match how our database is actually built. That's expected, since your note says "CP entities pending team review". The simplest fix is to **show only the IDs from our side that you store or receive**. That's what we did for your side in our ERD.

| Your box | How it really works on our side | Suggested change |
|---|---|---|
| **Customer** | Our customer profile | Keep only `customerId`. |
| **Customer Membership** | Our Premium membership table. You never receive it. You only get the customer's current tier as `membershipTier` (`STANDARD` or `PREMIUM`) inside the quote request (`POST /quotes`) and the booking request (`POST /bookings`). | Remove the box. The tier is already a field on your Quote. |
| **Payment** (PK `paymentRef`) | Our payment table has its own internal id. `paymentRef` is Stripe's payment reference, which exists only once a payment succeeds. The same table also holds Premium membership payments. | Keep only `paymentRef`, labelled "Stripe payment reference". |
| **Customer Order** (with `bookingRef`, `outcomeVersion`) | Our checkout order. Its id is the `cpOrderId` we send you. Your `bookingRef` and the outcome version are kept in a separate table, our local copy of your booking, not on the order. | Keep `cpOrderId`, `quoteId` and `roomId`. Remove `bookingRef` and `outcomeVersion`. |
| **Review** (with `serviceStars`, `friendlinessStars`, `roomStars`) | Our review, with the three category scores as separate rows. Reviews are split across 2 databases by `providerId`. | Keep only `reviewId`, `providerId` and `bookingRef`. Ratings reach you only through the rating-statistics call (`GET /providers/{providerId}/rating-stats`), never as raw reviews. |
| **Review Feedback** | The preset feedback options a customer ticked. Never sent to you. | Remove the box. |
| **Event Favourite / Regional Event** | Our events and favourites | Keep only `eventId` and `cityId`. That's what our event message (`event.favorited`) sends you, along with the event's name, location and dates. |
| **Event Notification** | Our notification table, plus a table storing the 2 providers you suggest for an event | Remove it, or keep one box labelled "stores the 2 providers PP suggests for an event". |

---

## C. Nice to have: missing cross-portal lines

Your legend says dashed lines are cross-portal references, but some IDs you store don't have a line yet:
- `quoteId`: our Customer Order → your Quote
- `paymentRef`: our Payment → your Booking Request
- `customerId`: our Customer → your Quote, Booking Request and Booking
- `cpOrderId`: our Customer Order → your Booking Outcome and Return Payout
- `providerId`: our event notification (the 2 suggested providers) → your Provider

---

## D. Worth checking (no drawing needed if handled in code)

**Kafka message tracking.** We agreed that:
- a receiver ignores a message whose `messageId` it has already processed;
- a sender resends a request until it gets a reply.

Your unique `cpOrderId` on Booking Request and unique `outcomeId` on Booking Outcome already cover bookings and outcomes. Nothing in your ERD records this for:
- booking cancellations (`booking.cancel`);
- event requests (`event.favorited`);
- outcome calls to us that are still waiting for our acknowledgement.

That's fine if your code handles it. Otherwise a small "processed messages" and "pending outgoing messages" table would cover it.

**Ratings for search and event suggestions.**
- Search results show each provider's `overallRating`.
- For event suggestions we agreed you pick the 2 providers with the highest rating in the city, and a tie goes to the one with more reviews.
- Your ERD has nowhere to keep ratings, which is fine if you call our rating-statistics endpoint (`GET /providers/{providerId}/rating-stats`) each time. If you want to cache them, you'll need a small table holding the rating and review count per provider.

**Field names.** Database names like `companyName`, `providerType` and `nightlyRate` are fine, as long as the API returns the agreed names: `name`, `type` and `pricePerNight`.

---

## Already matching (no change needed)

- **Booking Outcome**, including unique (`cpOrderId`, version), which matches our rule of ignoring older updates.
- **City** with `timeZone`.
- **Room Identity**: a room keeps the same id after its listing is archived, so old bookings still resolve.
- **Room Listing, Room Image, Room Amenity and Discount Package.**
- **Booking Request** with accepted/rejected, which covers refusing a paid order when the rooms are gone.
- **Booking** with `quoteId`, `paymentRef`, dates and guest counts.

**In short:** A1–A3 add 5 fields and A4 is one decision. B mostly removes detail you don't need from our side.
