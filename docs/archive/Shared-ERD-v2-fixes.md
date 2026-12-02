# Shared ERD v2: fix list

**Diagram:** the "Shared ERD v2" sheet, titled "RoomScanner · Integrated ERD (Customer Portal + Provider Portal)". This is the squad's single unified ERD.
**Checked by:** Team 12 · **Date:** 30 Nov 2026, against the version saved at 19:11 · **Status:** approved by Group 10 and applied by Team 12 on 30 Nov 2026
**Applied with two small adjustments:** the caption (#20) also moved 50 px down, because the PP frame had moved 50 px down and its bottom edge would otherwise cut through the text; the last bend of the line in #10 moved 2.5 px so the line meets the centre of the `correlationId` row.
**Checked against:** our data dictionary, what the two teams agreed for the API and Kafka, and a layout check (overlaps, lines through tables or notes, loose line ends)

> **Now superseded by sheets "Shared ERD v3" and "Shared ERD v4" (2 Dec 2026).** v3 is v2 with every fix below. It differs from v2 in these ways:
>
> - The Discount Package → Quote line (`policyId`) is settled: it is now green, like its component, and has no "A2: confirm" label.
> - Five lines were re-routed: three from Provider Account and the two from our `customer` into PP Quote and PP Booking Request.
> - Our CP Redis note lists the Google sign-in keys (`sso-state:{state}` and `sso-ticket:{ticket}`, 10 minutes each).
> - Every one of the 84 lines carries a relationship name (italic, in the line colour), read from the one end to the many end. The key legend explains this.
>
> **Sheet "Shared ERD v4" is the copy to submit.** It is v3 with every relationship name written as a sentence: first table, *relationship*, second table, e.g. customer *places* booking_order. The data dictionary's relationship index uses the same sentences.
>
> The names on Group 10's lines are our proposal, for Group 10 to check.

Most of the sheet is right (see "Checked and fine" at the end). There are 23 fixes, grouped by who owns them.

## How to apply

- Edit one copy at a time. Whoever edits sends the file to the other team, who replaces their copy of the sheet with it.
- Apply every item. All the choices have been made, so nothing is waiting for an answer.
- Text in "quotes" is exact: either the current text to find or the new text to put in. The new notes are short enough for a note cell (about 200 px wide, roughly 34 characters).
- To add a row, copy a row of the same table, make the table 26 px taller and move the rows below it down 26 px. Where #1 and #7 add rows, nothing is in the way.

## 1. Customer Portal half · Team 12 · must fix

| # | Where | Problem | Fix |
|---|---|---|---|
| 1 | `kafka_request` | No `operation` column. Each portal has only one request topic and one response topic, so this column is the only thing that says what was asked. | Add a row after `reply_topic`: `operation`, `text`, note "e.g. booking.create". |
| 2 | `booking_command.request_id` | The key is "FK", but our design has "FK,UQ". The unique key is what makes its 0..1 to 0..1 line to `kafka_request` one-to-one. | Change the key to "FK,UQ". |
| 3 | Dashed line `city.city_id` → PP `City.cityId` | The PP end shows 0..1. Every CP city is a copy of exactly one PP city, as the row note "must equal PP City.cityId" already says. | Make the PP end exactly one (`endArrow=ERmandOne`). Our end stays 0..1. |
| 4 | `inbox_message.source_event_id` note | "PP messageId" leaves out booking outcomes: we spot a repeated outcome by its `outcomeId`. | Change the note to "PP outcomeId or messageId". |
| 5 | `core_outbox.message_id` note | "messageId on every Kafka message" is too broad: this table also holds emails and notifications, which never go on Kafka. The red dashed line from this row to PP `Processed Message.messageId` is right and stays: the commands we send to PP carry this id as their `messageId`. | Change the note to "messageId of commands to PP". |

## 2. Provider Portal half · Group 10 · must fix

| # | Where | Problem | Fix |
|---|---|---|---|
| 6 | `City.cityId` (PK) and `Branch.cityId` (FK) | The type is "UUID", but the agreed city ids are short text codes made of the country and the city, like "VN-HCM" or "AU-SYD". A UUID column can't hold them. | Change both types to "VARCHAR(16)". CP's `city.city_id` is already `text`. |
| 7 | `Discount Package` | No `name` column, but the room details you send us include the Premium discount's name. | Add a row after `providerId`: `name`, `VARCHAR(255)`, no note. |
| 8 | `Pending Outgoing Message.availableAt` note, and the "Agreed scope" note | "Send time (2 months before event)" and "2.10 Ultimo (Kafka event publish, 2-month timing)" say that PP waits for the 2-month mark. We agreed that CP decides the timing: CP sends `event.favorited` when the notification is due, and PP publishes its answer straight away, with no scheduler on PP's side. | Change the availableAt note to "Next send or retry time". In the scope note, replace "2.10 Ultimo (Kafka event publish, 2-month timing)" with "2.10 Ultimo (Kafka event publish; CP decides the 2-month timing)". |
| 9 | `Pending Outgoing Message.attemptCount` note | "Resend until reply (PP-RATING-U02)" also covers event notifications. CP never replies to `event.notification`, because it is published on the event topic, so those rows would be resent forever. | Change the note to "Resend until reply (not events)". An `event.notification` row is finished once it's published. |
| 10 | `Processed Message.correlationId`, and the red dashed line into it from our `kafka_request` | The note "Reply goes to CP on the response topic" isn't true for `event.favorited`, whose answer goes on the event topic. The line ends on the table itself rather than the `correlationId` row. It lands at the right height today, but it won't follow the row if the table changes. | Change the note to "Echoed in the reply". Reattach the line's end to the `correlationId` row. |
| 11 | Money columns: `Quote.subtotal`, `discount` and `total`; `Room Listing.nightlyRate`; `Archived Room Listing.nightlyRate`; `Return Payout.amount`; `Booking Request.paidAmount` | They are "NUMERIC(12,2)". We agreed that money is sent as a whole number in the currency's smallest unit (cents for AUD and USD, whole dong for VND), and the CP side stores it that way. | Change all 7 to "BIGINT", holding the amount in the smallest unit, as CP's `*_minor` columns do. Then nothing needs converting between your database and the messages. `Discount Package.value` can stay NUMERIC, since it also holds percentages. |

## 3. Whole sheet · both teams · should fix

| # | Where | Problem | Fix |
|---|---|---|---|
| 12 | Everything red: the "Proposed for scope" chip; `Quote.adults` and `children`; `Booking Request.paidAmount`, `paidCurrency` and `paidAt`; the two Kafka tables; the 3 dashed lines from our `core_outbox`, `kafka_request` and `inbox_message` | Red means "proposed", which reads as "not agreed yet". Both teams have agreed all of these, and this is now the final ERD. Red is also the only colour on the sheet that isn't a component. | Give each item its component colour and take out the word "proposed". The exact edits are in "#12 step by step" under this table. |
| 13 | Our old "Legend" box (first row of boxes under the CP frame, 3rd box) | Its first line, "Orange = core DB · Green = review shard (×2) · Grey = Provider Portal (not ours)", is wrong now, because colour means component. It also explains "Rnn" and "★", and neither appears on the sheet. | Move its key markers into the key legend (#14), then delete the box. |
| 14 | "Key and relationship legend" box | The sentence "Table groups (header colour; a line takes the colour of its parent table): blue provider & organisation, green room catalogue & inventory, orange quote & booking, purple payout & outcome." lists 4 colours, but the sheet uses 8 (the chips next to the title). The box explains PP's key markers (UK, UK*, FK*, REF, EXT) but not CP's (UQ, UQ1, ref, and "?" after a type). | Replace that sentence with "Header colour = component (see the chips next to the title)." Add "CP rows: UQ = UK, UQ1 = UK*, ref = REF, ? after a type = nullable." That's less work than renaming every CP key. Lower-case vs upper-case types can stay. |
| 15 | "Integrated legend" box | Its last sentence, "Tables marked pp_* in CP ERD v2 are replaced by the real PP tables.", points at a sheet that's no longer used. | Delete that sentence. |
| 16 | The 9 teal review tables | Nothing shows which tables live on the 2 review shards, and `review_locator` (core DB) looks the same as the 8 shard tables. That split is why lines such as `review_locator` → `review` are dashed. | Add " (shard ×2)" to the names of `provider_review_state`, `rating_category`, `feedback_option`, `review`, `review_score`, `review_feedback`, `review_archive` and `review_outbox`, and " (core DB)" to `review_locator`. In the key legend, add "(shard ×2) = on each of the 2 review shards; all other CP tables are in the core DB." |
| 17 | Our notes "Redis (not tables)" and "Not drawn for readability" | Both describe CP only, but on a shared sheet they read as if they cover both portals. The money line is the exception: after #11 it holds for both. | Change the titles to "CP · Redis (not tables)" and "CP · Not drawn for readability". Move the line "Money = integer minor units + currency: AUD cents, whole VND, USD cents (Premium = 10000 USD)." from the second note to the key legend. |

### #12 step by step

1. **The 5 rows** (`Quote.adults` and `children`; `Booking Request.paidAmount`, `paidCurrency` and `paidAt`): row fill "#FFFFFF" and row border "#E3E3E3", like the rows around them, and note text "#4F5B5B". Remove "PROPOSED: " from the start of their notes, and clear the `paidCurrency` note, which is only "PROPOSED".
2. **The two Kafka tables:** a solid "#4A4A4A" outline instead of the red dashed one, like our Kafka tables, and note text "#4F5B5B". Rename them "PP · Processed Message" and "PP · Pending Outgoing Message".
3. **The 3 dashed lines** from our Kafka tables become "#4A4A4A" (Kafka messaging) and stay dashed. Leave the red line from `Discount Package` to `Quote` and its "A2: confirm" label as they are for now.
4. **The labels:** delete the "Proposed for scope" chip. It's the last chip, so no gap is left. Change the PP frame title to "PROVIDER PORTAL". In the caption (#20), delete its last part, "red = proposed", and the "·" before it. In the "Integrated legend", delete the sentence "Red dashed = proposed: not in the current PP ERD but needed for the agreed scope." In the "Agreed scope" note, change "Proposed PP additions for this scope:" to "PP additions for this scope:".

## 4. Small things · either team · nice to have

| # | Where | Problem | Fix |
|---|---|---|---|
| 18 | Dashed line `booking_mirror.partner_version` → PP `Booking Outcome.version` | It joins two non-key columns, and a version number on its own doesn't identify an outcome. Our order and booking already have their own lines to PP. | Delete the line. The row note "← Booking Outcome.version" stays. |
| 19 | PP notes on `Booking.paymentRef` ("CP payment identifier"), `Booking Request.paymentRef` ("Unique CP payment identifier"), and `Booking Outcome.originalPaymentRef` and `Return Payout.originalPaymentRef` (both "Original CP payment identifier") | The value is Stripe's payment reference, which CP passes on. Our own payment id is a different column. | Change them to "Stripe payment ref (via CP)", "Unique; Stripe payment ref" and "Original Stripe payment ref". |
| 20 | Caption "Cross-portal references (Kafka contract ids) · …" (x 3370, y 4194) | The line from `booking_order` to Provider Account runs through the text. | Move the caption to x 5400 at the same y. Its 1600 px width fits in the gap between the line at x 5340 and the next one at x 7250. |
| 21 | The lines from `notification_suggestion` and from `provider_review_state` into Provider Account | They run on top of each other for about 57 px at x 4326, just right of Provider Account, so you can't tell them apart there. | In the `notification_suggestion` line, change the waypoints (4326, 3788) and (4326, 3698) to (4380, 3788) and (4380, 3698). |
| 22 | "Formatting and merge changes" box (second row of boxes under the CP frame, 3rd box) | It's a change log, not part of an ERD. | Delete it, then close the gaps in both rows of boxes (#13 leaves one too). |
| 23 | Title "RoomScanner · Integrated ERD (Customer Portal + Provider Portal)" | It has no squad, teams, milestone or date. | Change it to "RoomScanner · Integrated ERD (Customer Portal + Provider Portal) · Squad 6 · Team 12 + Group 10 · Milestone 1 · 2026-12-04". It fits in the title box. |

## Checked and fine

- **CP half:** all 30 tables match our design (columns, keys, types and nullability) apart from #1 and #2, and all 39 relationships inside CP have the same cardinalities.
- **Cross-portal lines:** every link from our design is there, plus the extra lines we asked for.
- **Our earlier requests are done:** guest counts on Quote, paid amount and time on Booking Request, one payout row per order, our full design as the CP half, and the two Kafka tables (with the rating cache in Redis).
- **PP fields:** everything the quote and booking-outcome messages need is stored.
- **Layout (version saved at 19:11):** no overlapping tables, no line through a table, no loose line ends and no diagonal line pieces.
