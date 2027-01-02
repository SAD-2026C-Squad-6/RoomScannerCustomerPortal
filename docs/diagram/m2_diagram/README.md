# Design docs: what to read, in what order

**Team 12 · Customer Portal · Milestone 2** · Last updated: 2027-01-02

These are the Milestone 1 diagrams brought up to date with what the team has agreed and built since. The versions we submitted for Milestone 1 are kept unchanged in [`m1_diagram/`](../m1_diagram/README.md).

Every sheet shows the **whole design**, including the parts we have not built yet. A small label on a box says how far it is:

| Label | Meaning |
|---|---|
| Green, "On dev" | Merged and working on the `dev` branch |
| Amber, "PR open" or "Draft PR" with its number | Written, but not merged or only partly merged |
| Grey with a dashed border, "Planned" with a card number | Agreed, but not built yet |

The labels show the state on **2 Jan 2027** on the frontend sheets, on **25 Dec 2026** on the backend sheets, and on **27 Dec 2026** on the two data models. The shared data model uses "Built", "In review" and "Planned" instead, because Team 11 reads it too.

## 1. The diagrams

Each diagram is its own draw.io file. On the container and component sheets, hover over a line or a box to read what it does.

| Diagram | File | Explained in |
|---|---|---|
| Backend container | [`BE-Container.drawio`](BE-Container.drawio) | [Backend container write-up](BE%20docs/CP-backend-container.md) |
| Backend components: Booking & payment | [`BE-Booking-Payment.drawio`](BE-Booking-Payment.drawio) | [Backend component diagrams](BE%20docs/BE-component-diagrams.md) §3 |
| Backend components: Events & notifications | [`BE-Events-Notifications.drawio`](BE-Events-Notifications.drawio) | [Backend component diagrams](BE%20docs/BE-component-diagrams.md) §4 |
| Frontend container | [`FE-Container.drawio`](FE-Container.drawio) | [Frontend container write-up](FE%20docs/CP-frontend-container.md) |
| Frontend components: Booking | [`FE-Booking.drawio`](FE-Booking.drawio) | [Frontend component diagrams](FE%20docs/FE-component-diagrams.md) §3 |
| Frontend components: Payment | [`FE-Payment.drawio`](FE-Payment.drawio) | [Frontend component diagrams](FE%20docs/FE-component-diagrams.md) §4 |
| Customer Portal data model | [`CP-ERD.drawio`](CP-ERD.drawio) | [Data dictionary](ERD%20docs/CP-data-dictionary.md) |
| Shared data model with the Provider Portal | [`Shared-ERD.drawio`](Shared-ERD.drawio) | [Data dictionary](ERD%20docs/CP-data-dictionary.md) §12 |

On the shared data model, the Provider Portal half is Team 11's own design as it was on 4 Dec 2026.

### Feature traces

Each trace is a container diagram with the path of one feature highlighted and numbered. The steps are listed on the picture itself, so the same file works in a document and on a slide.

| Trace | Editable | Picture |
|---|---|---|
| Backend 1: booking and paying | [drawio](Traces/BE_Trace1_Booking.drawio) | [png](Traces/BE_Trace1_Booking.png) |
| Backend 2: event reminder | [drawio](Traces/BE_Trace2_Event_Reminder.drawio) | [png](Traces/BE_Trace2_Event_Reminder.png) |
| Backend 3: review and ratings | [drawio](Traces/BE_Trace3_Review_Rating.drawio) | [png](Traces/BE_Trace3_Review_Rating.png) |
| Frontend 1: search, book, pay | [drawio](Traces/FE_Trace1_Search_Book_Pay.drawio) | [png](Traces/FE_Trace1_Search_Book_Pay.png) |
| Frontend 2: Premium and favouriting an event | [drawio](Traces/FE_Trace2_Premium_Favourite.drawio) | [png](Traces/FE_Trace2_Premium_Favourite.png) |
| Frontend 3: Google sign-in | [drawio](Traces/FE_Trace3_Google_SignIn.drawio) | [png](Traces/FE_Trace3_Google_SignIn.png) |

## 2. Get the picture: the three walkthroughs

Read these first to see the whole system working, then go into the detail. All three follow the same customer, Liv, from sign-up to review, with the **same section numbers**:

| § | Story step | [Data](ERD%20docs/CP-walkthrough.md) (tables) | [Backend](BE%20docs/CP-backend-walkthrough.md) (modules, components) | [Frontend](FE%20docs/CP-frontend-walkthrough.md) (screens, hooks, services) |
|---|---|---|---|---|
| 0 | Before anyone signs up | Reference tables, bucket map | City list from PP | App start, reference lists |
| 1 | Sign up and log in | account, tokens, Auth Redis | Security, Account, Google | Auth module, token refresh |
| 2 | Profile | customer, avatar key | Account, RustFS | Profile module |
| 3 | Search | kafka_request | Search → Partner client → PP | Search → Provider → Room |
| 4 | Becoming Premium | premium_subscription, payment_attempt | Premium → Booking & payment → Stripe | Membership → Payment → Stripe |
| 5 | Regional events | regional_event, event_favorite, notification | Events & notifications, reminder | Event, Admin, Notification |
| 6 | Booking and paying | booking_order … booking_mirror | Booking & payment components | Booking + Payment components |
| 7 | Cancellation | booking_command, return_payout | Order service (cancel part), Outcome service · PR #152 | BookingCard, useCancelBooking |
| 8 | My bookings | (read only) | Booking read service + Review | BookingTable, BookingDetail |
| 9 | Writing a review | bucket map, review shards, review_locator | Review, shards, eligibility | Rating module |
| 10 | Ratings shown on PP (and on our provider page) | Cache Redis key | rating.stats.get, cache-aside | The same stats via `GET /providers/{providerId}/rating-stats` |
| 11 | Notifications | notification, suggestions | Notification service, push, email | Socket client, Notification module |
| 12 | Plumbing | outbox, inbox, kafka_request | Partner client, Background jobs | HTTP library, Shared state |

## 3. Then the detail: why it is built this way

| Read | Answers |
|---|---|
| [Backend container write-up](BE%20docs/CP-backend-container.md) | Why a modular monolith, which modules, data stores, Kafka, external systems; what changed since Milestone 1 |
| [Backend component diagrams](BE%20docs/BE-component-diagrams.md) | Why each component exists; decisions B1 – B12 and E1 – E8 with their trade-offs |
| [Frontend container write-up](FE%20docs/CP-frontend-container.md) | Why Medium modularized components, the layers, the HTTP library, Zustand, guards, socket, redirects |
| [Frontend component diagrams](FE%20docs/FE-component-diagrams.md) | Why Booking + Payment; decisions FB1 – FB7 and FP1 – FP6 |
| [Data dictionary](ERD%20docs/CP-data-dictionary.md) | Reference: every table, column, relationship (R01 – R71) and design decision (D1 – D14) |
| [API contract](../../api-contract/) | Every endpoint and Kafka operation, with schema and example |

Each of our documents also lists what changed since Milestone 1.

## 4. Which doc answers which question

| If asked… | Look in |
|---|---|
| "What changed since Milestone 1?" | BE container Part 1 · FE container "Changes since Milestone 1" · data dictionary §13 |
| "Why a modular monolith and not microservices?" | BE container §2.1 |
| "Why are booking and payment one module?" | BE container §2.2 · BE components B1 |
| "Why Kafka? How do you stop lost or duplicate messages?" | BE container §2.4 · BE components §2.3, §2.5, B7, B8 · data dictionary §11 |
| "Why Stripe's hosted page? How do you avoid charging twice?" | BE components B3 – B5 · FE components FP1, FP4 |
| "What if the server crashes after payment?" | BE components §6 · BE walkthrough §6 |
| "How is 11 February worked out?" | BE components E2 · data walkthrough §5 |
| "Why are reviews sharded? How do you find the right shard?" | BE container §2.3 · data walkthrough §9 · data dictionary §10 |
| "How are statistics cached?" | BE walkthrough §10 · data dictionary §10 |
| "Why Zustand? Where does global state live?" | FE container §2.5 |
| "Where does the frontend call the backend?" | FE container §2.3 – §2.4 · FE components §2 |
| "Is the route guard your security?" | FE container §2.7 |
| "What if the WebSocket drops?" | BE components §2.4 · FE container §2.8 |
| "Show a feature trace through the containers" | The [traces](Traces/) · BE container Part 3 · FE container Part 3 |

## 5. Keeping the diagrams up to date

When a card is merged:

1. Open the sheet, change the label on the box from amber or grey to green "On dev", and update the date in the legend.
2. If the box is on a container sheet, update the status line at the top of the traces that use it, and export the PNG again (File → Export as → PNG, zoom 150 %).
3. Update the build-status table in the matching document.

If a table changes, update the data dictionary and both data models together.

## Archive

[`docs/archive/`](../../archive/) keeps older records:
- the Shared ERD v2 fix list;
- the frontend conflicts that were fixed on 1 Dec;
- the old drawing plan for the backend component diagrams.
