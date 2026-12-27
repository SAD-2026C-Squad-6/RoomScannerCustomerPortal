# Design docs: what to read, in what order

**Team 12 · Customer Portal · Milestone 1** · Last updated: 2026-12-02
All diagrams are sheets in [`CP-diagram.drawio`](CP-diagram.drawio). Sheets left of the `___Retired on Left___` divider are old versions.

At the presentation the lecturer asks us to explain and justify the data model, the architecture and the feature traces (M1-D01, M1-P01 – P03). Read the **walkthroughs first**, to see the whole system working, then go into the detail.

## 1. Get the picture: the three walkthroughs

All three follow the same customer, Liv, from sign-up to review, with the **same section numbers**:

| § | Story step | [Data](ERD%20docs/CP-walkthrough.md) (tables) | [Backend](BE%20docs/CP-backend-walkthrough.md) (modules, components) | [Frontend](FE%20docs/CP-frontend-walkthrough.md) (screens, hooks, services) |
|---|---|---|---|---|
| 0 | Before anyone signs up | Reference tables | City list from PP | App start, reference lists |
| 1 | Sign up and log in | account, tokens, Auth Redis | Security, Account, Google | Auth module, token refresh |
| 2 | Profile | customer, avatar key | Account, RustFS | Profile module |
| 3 | Search | kafka_request | Search → Partner client → PP | Search → Provider → Room |
| 4 | Becoming Premium | premium_subscription, payment_attempt | Premium → Booking & payment → Stripe | Membership → Payment → Stripe |
| 5 | Regional events | regional_event, event_favorite, notification | Events & notifications, reminder | Event, Admin, Notification |
| 6 | Booking and paying | booking_order … booking_mirror | Booking & payment components | Booking + Payment components |
| 7 | Cancellation | booking_command, return_payout | Booking service, Outcome service | BookingCard, useCancelBooking |
| 8 | My bookings | (read only) | Booking service + Review | BookingTable, BookingDetail |
| 9 | Writing a review | review shards, review_locator | Review, shards, eligibility | Rating module |
| 10 | Ratings shown on PP (and on our provider page) | Cache Redis key | rating.stats.get, cache-aside | The same stats via `GET /providers/{providerId}/rating-stats` |
| 11 | Notifications | notification, suggestions | Notification service, push, email | Socket client, Notification module |
| 12 | Plumbing | outbox, inbox, kafka_request | Partner client, Background jobs | HTTP library, Shared state |

## 2. Then the detail: why it is built this way

| Read | Sheet | Answers |
|---|---|---|
| [BE container write-up](BE%20docs/CP-backend-container.md) | BE Container v2 | Why a modular monolith, which modules, data stores, Kafka, external systems; what changed from v1 |
| [BE component diagrams](BE%20docs/BE-component-diagrams.md) | BE - Booking and Payment · BE-Noti & Event | Why each component exists; decisions B1 – B12 and E1 – E8 with their trade-offs |
| [FE container write-up](FE%20docs/CP-frontend-container.md) | FE Container | Why Medium modularized components, the layers, the HTTP library, Zustand, guards, socket, redirects |
| [FE component diagrams](FE%20docs/FE-component-diagrams.md) | FE Booking Component · FE Payment Component | Why Booking + Payment; decisions FB1 – FB7 and FP1 – FP6 |
| [Data dictionary](ERD%20docs/CP-data-dictionary.md) | Shared ERD v4 | Reference: every table, column, relationship (R01 – R69) and design decision (D1 – D13) |
| [API contract](../../api-contract/) | — | Every endpoint and Kafka operation, with schema and example |

## 3. Which doc answers which question

| If asked… | Look in |
|---|---|
| "Why a modular monolith and not microservices?" | BE container §2.1 |
| "Why are booking and payment one module?" | BE container §2.2 · BE components B1 |
| "Why Kafka? How do you stop lost or duplicate messages?" | BE container §2.4 · BE components §2.3, §2.5, B7, B8 · data dictionary §11 |
| "Why Stripe's hosted page? How do you avoid charging twice?" | BE components B3 – B5 · FE components FP1, FP4 |
| "What if the server crashes after payment?" | BE components §6 · BE walkthrough §6 |
| "How is 11 February worked out?" | BE components E2 · data walkthrough §5 |
| "Why are reviews sharded, and how are statistics cached?" | BE container §2.3 · BE walkthrough §9 – §10 |
| "Why Zustand? Where does global state live?" | FE container §2.5 |
| "Where does the frontend call the backend?" | FE container §2.3 – §2.4 · FE components §2 |
| "Is the route guard your security?" | FE container §2.7 |
| "What if the WebSocket drops?" | BE components §2.4 · FE container §2.8 |
| "Show a feature trace through the containers" (M1-P02) | BE container Part 3 · FE container Part 3 · the walkthroughs |

## Archive

[`docs/archive/`](../../archive/) keeps the records that were replaced:
- the Shared ERD v2 fix list;
- the frontend conflicts that were fixed on 1 Dec;
- the old drawing plan for the backend component diagrams.
