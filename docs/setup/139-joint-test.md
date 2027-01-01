# Joint Kafka test with Team 11 (#139)

**Status on 1 Jan 2027: preparation only, no run is recorded here yet.** Minh and Tài use this sheet with the Provider Portal (PP) operator. Start the connection check as soon as access arrives. The first target (29–31 Dec) has passed. Confirm a new slot with PP, before the code freeze on Wed 6 Jan if possible.

Use the [agreement](../team11-agreements.md), [external contract](../api-contract/Team12_API_Contract_External.md), [hosting plan §6](../plans/infra/38-kafka-hosting-plan.md) and the [payment points](../team11-agreements.md#payments). Record the actual builds at the start. A test with the fake PP belongs in local evidence only.

## 1. Decide which checks can run

| Check | What the team needs |
|---|---|
| Connection | PP shares the Tailscale machine, advertised address on 9092, CP login privately, group permissions, temporary topic and an operator. This check can run before seeding or enabling payments. |
| Booking | PP's `booking.quote.create` and `booking.create` must be connected first ("not connected yet" in their document, 1 Jan). Confirm agreement questions 1 and 6 (question 4, Kafka only, was answered on 30 Dec). Verify quote names or the search fallback (#176), Kafka outcomes and explicit nulls. `dev` has #152 (cancellations and payouts) since 1 Jan. For a new payment, confirm the shared Stripe **test** account, the return account and a local listener for that same account. For returns use the immediate-funds test card in the payment points. Point the listener to the actual backend host port. A temporary CP account cannot prove the joint return flow. |
| Ratings and reviews | Enable `reviews` with both shards. Ratings (#126) can run independently. To write a review, use a build with #154 (on `dev` since 1 Jan), PP's reference mapping and the complete denial fields in question 5. |
| Events and live notices | Check #132 is in the running build for the event exchange. Browser delivery (#101, #130) is on `dev` since 1 Jan. Record Kafka receipt, REST inbox and live UI separately. |
| Restart | Agree the time and machine owner first. Only the PP operator restarts their broker. Keep its volume. |

R2 and R3 form one sequence. Capture the baseline before the review write. If a prerequisite is absent, mark just that row **blocked**, name the owner and continue independent rows. Never copy credentials, cookies, full payloads, payment details or raw environment output into evidence.

## 2. Verify the link before the business flows

1. Use the [full setup §3](full-stack.md#3-start-it-with-team-11s-kafka). Keep settings in ignored `infra/.env`. CP uses `CP_PARTNER_CLIENT=kafka`, group `sea-cp`, SCRAM-SHA-512 and initially `SASL_PLAINTEXT` over Tailscale. When PP supplies its CA and enables TLS use `SASL_SSL` with the [certificate setup](../../infra/certs/README.md). Keep the test on private networks. Agree any LAN fallback and listener change with PP.
2. Check the advertised host returned by Kafka metadata from the CP machine **and the backend container network**. A reachable bootstrap port and healthy HTTP endpoint alone prove neither authenticated Kafka access nor a working advertised listener. If the listener points to localhost or a Docker-only name, PP must correct it. Do not start the seeded stack early for this check.
3. PP creates `test.cp-pp` with temporary grants. Start both consumers first, CP with `sea-cp.check` and PP with a separate permitted test group. CP sends a unique marker. PP reads it and sends a different marker tied to the first. CP reads that reply. Record both directions, partition and offsets. Ask PP to remove the topic and its temporary grants after the check.
4. After the seeded stack in §3 starts, compare effective topic and group permissions with [agreement §2](../team11-agreements.md#2-topics). PP creates six business topics. CP explicitly creates `cp.events` at startup and PP writes it. Verify all seven have one partition each and auto-creation is off. PP uses separate catalogue and booking groups. Ask PP for redacted broker-side evidence that invalid logins and unauthorized topic access are rejected. Verify a second CP startup with `cp.events` already present. Use one CP application instance for this rehearsal.

## 3. Load the agreed fixtures once

Use a fresh isolated Compose project with free host ports. Keep existing databases and volumes untouched. First fill the empty databases **from 29 Dec 2026 07:00 inclusive to 30 Dec 07:00 exclusive, Vietnam time**. That window is 29 Dec in UTC. Starting on another date shifts the stays. Reuse this project and its volumes on later days.

From `infra`, after [full setup §1](full-stack.md#1-fill-in-infraenv-once), check the service list before starting. Leave Compose profiles unset for the shared broker. Stop if the list includes `fake-pp` or `kafka-local`. Keep the same project name for every command in this session.

```powershell
$stack = @('-p','rscp-joint','-f','docker-compose.yml','-f','compose.full.yml')
docker compose @stack config --services
docker compose @stack up -d --build --wait
docker compose @stack ps
Get-Content -Raw ../docs/setup/139-seed-check.sql |
  docker compose @stack exec -T core-db sh -c 'psql -X -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -P pager=off'
```

The [read-only query](139-seed-check.sql) starts with 42 expected IDs and left joins the actual rows. **42 output lines alone cannot prove a match.** Compare each row with [the handoff](../team11-test-bookings.md) and PP's returned mapping. Match order, customer, provider, room, local dates, occupancy and USD cents. Check the CP quote ID and booking reference against PP. Keep mappings private. A label such as `bkg_seed_b06` is never proof that PP uses that ID.

- On the original seed expect 38 confirmed, two cancelled and B06 pending in CP. B04 has a lost reply. PP has it pending, CP has an `UNKNOWN` order without a mirror. B05 was refused and is absent from the list. Confirm B13 totals 28,800 cents after discount.
- Stop the affected fixture if a row is missing, dates differ or IDs are unmapped. Have the owners reconcile the mapping, including review references on both shards. Do not edit applied migrations or resend a paid order to reconstruct its state.

## 4. Run and record each scenario

| ID | Action | Pass condition |
|---|---|---|
| B1 | Call `catalogue.cities.list`, then `catalogue.search` for VN-HCM for agreed future dates, select an available room and request a quote. Check IDs, dates, quantity, expiry and integer USD cents. | PP's quote supplies the snapshot fields or the same provider and room are found via search and `catalogue.provider.get` for those dates. The quote controls the price. |
| B2 | Use a **new** test checkout. Verify CP's payment webhook, `booking.create` on `pp.requests`, reply on `pp.responses`, then ask PP's receptionist to approve. | One paid order and one PP booking. Pending becomes confirmed through `booking.outcome`. CP acknowledges on `cp.responses` with `recorded=true`, `duplicate=false`. Compare My Bookings and the inbox. B06 can check approval alone, never checkout. |
| B3 | With PP, replay the same booking command, then the same outcome. On a separate agreed test case, send conflicting data for that outcome ID. | One booking and no second business notice. Repeated outcome returns `duplicate=true`. Conflict returns `INVALID_REQUEST` and the first result remains. No new charge. |
| B4 | On a separate agreed order, have PP deliver payout v4 before cancellation v3. Compare the return with the test transfer. | Both update independently. The booking ends cancelled and the payout retains v4, its amount and currency. Compare the cancellation with §7d and payout with §7e. |
| B5 | For a separate refused create, agree the refusal code with PP. Compare the reply, rejection outcome and customer notice. | No mirror or booking reference. §7c automatic return for unavailable rooms, amount mismatch or expired quote. Manual handling for `NOT_FOUND` or `INVALID_REQUEST`. A contradictory reason must be reconciled. |
| R1 | PP sends `rating.stats.get` on `cp.requests`. Try a single `providerId`, then `providerIds` lists of 1 and 50 distinct IDs with `scope: ["OVERALL"]`. | Single key is provider ID. List key is correlation ID even for one entry. Responses on `cp.responses` use correlation ID. Preserve input order, zero count and null average for an unrated provider. |
| R2 | Save the result for Saigon River Boutique. After R3 changes its ratings, replay the identical original request. Compare a fresh request with new IDs. Try 51 IDs. | Replay returns the first answer. New IDs read current stats. Oversize returns `INVALID_REQUEST`. A shard failure means the whole batch is unavailable. Test outages only in isolation. |
| R3 | With customer A and the **mapped** past B08, ask `booking.eligibility.get` using the PP booking ref as key, then write one review. For a denial use a future confirmed stay such as B07. | B08 belongs to A and the local stay has begun. Match the new review in My Bookings. A denial needs the reason, provider, property-local date, zone and checked time. No review is saved for B07. Rerun R2 and archive the test review after evidence is saved. |
| E1 | As a Premium user, favourite a test event and arrange a due reminder with the operator. Trace `event.favorited` on `pp.requests`, PP's rating query and `event.notification` on `cp.events`. | Match event key and original correlation ID. Expect at most two providers. No second answer on `pp.responses`. Verify one visible notice on a successful populated case. |
| E2 | Coordinate empty and unknown cities with PP, then a duplicate while processing and a delayed answer. | Empty city returns success with an empty list. Unknown city returns `INVALID_REQUEST`. An in-progress repeat waits for the original result. A late notification can still be handled. Recheck Premium and favourite eligibility before display. |
| X1 | At an agreed point, restart CP with one pending booking. Have PP restart its broker with its original volume. | Topics persist, both sides reconnect and the pending command reuses its IDs. Check `SENT` during retries. Exhaustion or an unusable reply can leave `UNKNOWN`. Both display `AWAITING_PP` and allow a valid late answer. Reconcile uncertainty before any new payment. |

## 5. Copy one row per attempt into the minutes

| Time and zone, case | Operators, builds and actual host or VM roles | Redacted trace IDs, topics and offsets | Expected and observed state, evidence link | Pass, fail or blocked | Fix owner and retest |
|---|---|---|---|---|---|
| _Fill during the test_ | | | | | |

Keep failed attempts alongside their retests. Link redacted Docker evidence and the minutes on [#139](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/139). Record the actual machine layout separately from container names. Leave the card open until the joint results and team workflow are complete.
