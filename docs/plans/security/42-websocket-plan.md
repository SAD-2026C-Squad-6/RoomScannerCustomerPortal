# Live notification connection and authentication — #42

Status: **backend side accepted by Tài on 13 December 2026**: the `notification.published_at` column is accepted (to be added to the data dictionary and ERD), and the booking outcome, notification row and outbox row are saved in one transaction (§4, step 3). Revised 14 December following [Nhật Anh’s frontend feedback](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/51#issuecomment-7687827829) and [#62](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/62). Save-time publication, the adapter and recovery changes await team review. Assignee: Minh. Reviewers: Tai (backend) and Nhat Anh (socket client and notifications page, #46). Depends on notification interface #35 and the [security plan #40](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/blob/docs/40-security-plan/docs/security/40-security-plan.md).

> **State on 1 Jan 2027:** built and on `dev`: the backend since 28 Dec (#129, PR #101), the browser side since 1 Jan (#130, PRs #171 and #185). How to switch it on: [live-notifications.md](../../setup/live-notifications.md).

This is design preparation with Tai's backend decisions recorded above; frontend review and contract synchronization are pending. Scope: endpoint, wire messages, authentication and how `NotificationPusher` targets one customer. The selected system remains FE Medium, Spring Boot BE Medium modular monolith, with selected Kafka/SSO/event features. This plan cannot establish implementation, runtime evidence or marks for the entire Milestone 2 submission.

## 1. Reconcile the M1 design first

The current internal contract §9 already specifies `WS /ws/notifications`, `GET /notifications` and `POST /notifications/{notificationId}/read`. The current component write-up §2.4 already gives Request handling ownership of sockets, with the module's Push sender handing over committed notices. Therefore the earlier presentation concern should now be described as **missing implementation-level authentication/delivery details**, not a claim that the latest design has no WebSocket flow.

The [module layout agreed in #57](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/57#issuecomment-7704208429) and [notification boundary in #62](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/62#issuecomment-7704209410) map M1 to packages under `com.roomscanner.cp`. Edward’s Events code and Nhật Anh’s notification and inbox logic share `eventnotification`. Edward’s Premium code lives in `premium`. Tài owns the partner consumer, and booking outcome handling in `bookingpayment`; Nhật Anh built the reminder job (#136). Shared Request handling (`shared`) owns WebSocket authentication, connections and sends.

Other modules use only the public interfaces and DTOs in `eventnotification.api`. Inside the module, `NotificationController` calls `NotificationInternalApi` in `service`. Controller-only request and response types stay in `dto`. REST and WebSocket both use the public `eventnotification.api.NotificationView`. Repositories remain internal. Keep socket state out of notification entities and repositories. Reflect these boundaries in the final C4 once implemented.

### 1.1 Sprint 3/4 versus later hardening

| Delivery | Scope |
|---|---|
| Sprint 3 foundation | Agree the #35 port, full DTO, `published_at` semantics and transaction ownership; preserve durable notice/outbox work and REST inbox ownership/visibility. #40 provides single-tab auth/session lifecycle. A logging-only pusher stub must be labelled as a stub, not live delivery. |
| Sprint 4 live integration | First-message authentication; strict Origin, timeout and bounded message/queue sizes; recipient isolation; expiry/logout checks; after-commit push; heartbeat and bounded reconnect; REST reconciliation; publication eligibility; proxy upgrade; failure/restart and real PP outcome tests. These correctness/security checks are not optional hardening. |
| Later hardening | Custom token-bucket/input-rate tuning, custom fragmented-frame assembly deadline beyond the server container's required whole-message limit, dedicated 4429 rate-limit response, p95 benchmarking and multi-replica fan-out. No advanced-limit/performance result is claimed until tested. |

Initial browser support follows #40: one active tab per browser session. Separate device/session families may still have sockets for the same customer; the server isolates and fans out to those authorized connections. Same-browser multi-tab refresh coordination is later and must not be implied by the server registry accepting several connections.

## 2. Proposed transport and connection protocol

Use native WebSocket with JSON over WSS, without STOMP/SockJS for this one server-push channel. It matches the existing frontend scaffold. SSE could support one-way updates but would change the selected contract; a broker-based STOMP design adds machinery not currently required. This choice is not a new microservice.

Browser WebSocket's constructor accepts a URL and optional subprotocols, not a custom Authorization-header argument [E1]. Proposed solution: **first-message authentication**. The handshake admits only a short-lived unauthenticated connection, which cannot receive application data. Send the in-memory CP JWE in the first JSON frame; never in the URL, subprotocol, logs or refresh cookie. A separate one-time WS-ticket endpoint is not needed for this initial design.

Backend path: `/ws/notifications`. External same-origin path also `/ws/notifications`, independently proxied with WebSocket Upgrade support; REST uses `/api` with prefix stripping. Configure Vite and deployment proxy for both paths. If `VITE_WS_BASE_URL` is set, it must be a trusted ws/wss origin compatible with the path builder, not user input. Use WSS outside explicit local development.

### State transitions

1. HTTP Upgrade: exact allowlist of browser `Origin` scheme/host/port, expected path, connection budget and TLS/proxy checks. No WebSocket subprotocol is selected initially; reject requests requiring an unsupported subprotocol. Reject unknown/missing/null Origin for this browser-only endpoint. Origin is defense in depth, not authentication; non-browser clients can forge it.
2. `AWAITING_AUTH`: start a 5-second deadline and accept only a text `auth` frame, maximum 16 KiB. No customer registry entry, business payload, subscription, ping loop or data lookup until authentication succeeds. Idle/invalid clients are closed.
3. Atomically move to `AUTHENTICATING` on the first auth frame; duplicate auth frames cannot start parallel validation or registration. Validate JWE through the same Security interface as REST (#40): algorithm/key/claims, expiry, account ACTIVE/version/role, live family in PostgreSQL and `revoked:{jti}` in Auth Redis. CUSTOMER only. Neither refresh cookies nor Google's tokens authenticate the socket. Never read a client-supplied customer ID.
4. On success, atomically register the socket under `customerId=account.account_id`, queue `auth.ok` before any notification frames, then enter `ACTIVE`. Store only necessary validated claims (account ID, role, family ID, jti, version, expiry); discard raw token after validation.
5. Keep one authenticated identity for that connection. Do not accept re-authentication/account switching in-band. At token expiry close; refresh through HTTPS and open a new socket. This keeps state transitions small and testable.
6. On close/error/logout, remove registry entry, expiry task and pending send work exactly once. Any queued work checks that the socket is still the same active generation.

Socket handshake route must be exempt from the usual REST bearer requirement **only to allow AWAITING_AUTH**. That is not permission to serve data anonymously. Do not treat Spring's default HTTP Principal as already authenticated or store a global ThreadLocal principal across asynchronous socket callbacks.

### Wire shapes (new control messages are proposals)

```json
{ "type": "auth", "accessToken": "<CP JWE from memory>" }
```

```json
{ "type": "auth.ok", "expiresAt": "2026-12-11T10:15:00Z" }
```

Existing contract data envelope, now requiring the full contract Notification DTO rather than the shortened example:

```json
{
  "type": "notification.created",
  "notification": {
    "notificationId": "677a8695-ede1-594d-bc08-3490246d3eca",
    "kind": "BOOKING",
    "title": "Booking cancelled",
    "body": "Your booking was cancelled. Your return payout is pending.",
    "createdAt": "2026-12-11T10:01:00Z",
    "readAt": null,
    "booking": {
      "orderId": "89105267-fc78-5eed-98e4-85e09ed719ae",
      "bookingRef": "bkg_example",
      "bookingStatus": "CANCELLED",
      "returnPayoutStatus": "PENDING"
    }
  }
}
```

Only one kind-specific object is included. EVENT includes brief event/location, up to two PP suggestions with all specified fields and a city search link; SUBSCRIPTION follows §9. No recipient ID, tokens, email address, internal dedupe key or outbox metadata goes on the wire. `notificationId` is the stable deduplication key for repeated frames, not a delivery sequence.

Proposed heartbeat frames: server `{"type":"ping"}`, client `{"type":"pong"}`. Clients otherwise send no business commands; mark-read stays REST. Validate exact message type/fields and string lengths; reject binary frames and malformed input. Never interpret content as HTML or execute arbitrary search links.

Proposed initial private close codes: 4401 invalid/revoked/expired authentication; 4403 wrong role; 4408 authentication timeout. Reserve 4429 for later rate-limit hardening; clients may handle it defensively with backoff but its emission is not an initial delivery requirement. Standard 1009 means oversized message, 1008 protocol violation, 1011 dependency/internal failure, 1001 shutdown and 1000 normal cleanup. Initial connection-budget rejection occurs at handshake. Close reasons contain no token/account details. A handshake rejection may appear as an opaque browser network failure; frontend must not rely on reading HTTP status from WebSocket construction.

## 3. Authorization throughout the connection

Before sending each notification, recheck Security's current account/family/revocation state using saved claims. Revalidate idle connections at the heartbeat interval, and schedule closure at access expiry. If the token's key is retired, the socket must also be invalidated: retain validated key ID and consult the active validation-key set. Do not retain an authenticated socket indefinitely because the initial JWE was valid.

On successful logout, notify Request handling to close all local connections for that family; auth-version changes close the account's connections. The persistent checks still protect against a missed local close event. Before-delivery checks can race with concurrent logout just as an already-authorized HTTP request can: a frame already transmitted cannot be recalled. State this limit rather than promising instantaneous revocation across networks.

Auth Redis or the Account validation interface unavailable: send no business payload, discard queued payloads and close 1011; reconnect later. The REST inbox likewise follows #40's fail-closed behavior. No fallback to trusting frontend role/subscription state.

Notification owns EVENT eligibility. It checks active Premium, the original favorite instance, event status, version and timing on publication and again before live delivery. Request handling never reads another module’s tables. BOOKING and SUBSCRIPTION remain available to standard customers.

**Publish on authorized save, visible at commit (proposal aligned with #62).** In the caller’s core transaction, Notification sets the immutable `notification.published_at` on the eligible IN_APP row and saves the snapshot, suggestions and one outbox item per new channel. EMAIL always has NULL publication time. A rollback exposes nothing. Neither the delivery worker nor a GET publishes inbox rows. A push failure cannot hold the inbox hostage.

For EVENT, correlate the PP reply to a durable CP request carrying the original favorite instance and expected event version in CP-local metadata. A lookup of the latest version alone can attach a late reply to a rescheduled event. Validate against that original context through Event/Premium APIs under coordinated locks or version checks that cover the commit, including concurrent removal, cancellation, expiry and renewal. Definitive ineligibility completes the incoming work without a visible notice. Unknown eligibility must leave the input retryable. Commit the dedupe decision, business update and notice/outbox inserts together before acknowledging the message. On a dedupe conflict, do not create child rows or another outbox item.

Keep published EVENT history after unfavorite, as ERD R17 intends. Hide it while Premium is inactive and allow it again after confirmed renewal. Apply the same visibility predicate to pages, totals, unread counts and mark-read. Return `404 NOTIFICATION_NOT_FOUND` for missing, foreign, EMAIL or currently hidden rows. A later failed eligibility check may suppress a **live push** but never clears publication or read history. A dependency failure is retryable. It cannot establish ineligibility.

## 4. `NotificationPusher` and the committed delivery flow

The proposed #35 port, `PushResult` and `NotificationView` belong to `eventnotification.api`. REST and WebSocket use the same notice view. Shared Request handling implements the port for live delivery. The logging stub stays inside `eventnotification.service` until the live adapter replaces it.

```java
public interface NotificationPusher {
    PushResult pushToCustomer(UUID customerId, NotificationView notice);
}
public enum PushResult { ACCEPTED, OFFLINE, RETRY }
```

`NotificationView` is the immutable public DTO. Never serialize the internal recipient or eligibility metadata. `ACCEPTED` means at least one eligible connection accepted bounded queue work. `OFFLINE` means no active connection and inbox-only completion. `RETRY` means a technical failure prevented acceptance. Notification handles business suppression before the call. The logging stub returns `OFFLINE` without writing notice text.

The Request handling adapter owns a concurrency-safe map `customerId -> connection IDs` and bounded serialized sends per connection. Use Spring's supported WebSocket handler/send synchronization facilities; concurrent callers must not write the same session unsafely [E2]. One customer may have independent device/session families; deliver to all that customer's eligible active connections, never a broadcast-to-all followed by frontend filtering. This does not add multi-tab refresh support (§1.1). The caller derives customer ID from the persisted notice, never the browser request. Before actual send, verify the current connection generation and auth again.

For queued EVENT frames, I propose a read-only `NotificationPushEligibility.mayPush(customerId, notificationId)` interface in `eventnotification.api`, subject to #35 review. A separate query service would recheck the recipient and original event context through read-only Event and Premium checks. Both the delivery worker and the socket adapter can use it. Keep it independent of `NotificationPusher` and the service implementing `NotificationApi.deliverPending` so that constructing the adapter cannot create a circular dependency.

The adapter must never import internal services or repositories or infer eligibility from the public DTO. On false, discard the frame. On unavailable eligibility, send no data and close the affected socket with 1011 for recovery. A failure after queue acceptance cannot retroactively change the worker result.

If one connection accepts and another fails, finish the delivery attempt and close the failed socket for REST recovery. An expired or slow socket must not suppress the customer's notice on other devices. No queue acceptance proves browser receipt. The inbox remains authoritative.

End-to-end booking example:

1. Receptionist accepts/cancels in PP. PP publishes its outcome on the agreed Kafka path. This is distinct from Stripe confirming payment.
2. The CP Partner client correlates the outcome and detects duplicates. For a newer booking outcome, `bookingpayment` calls `eventnotification.api.NotificationApi.notifyBookingOutcome(BookingNotice)` with the external DTO.
3. Proposed same-core transaction propagation joins Booking state, notification insert and channel-specific `core_outbox` work in one transaction. Notification owns its tables; Booking does not call its repository. If a module chooses asynchronous internal delivery instead, it must define a durable intermediate outbox path, not a fire-and-forget event. Tai accepted the same-core boundary; Nhat Anh must confirm its Notification API implementation in #35.
4. After commit the worker loads the published row and checks recipient, channel and current eligibility before calling the port. Definitive ineligibility finishes that push as `SUPPRESSED` while retaining `published_at`. Unknown eligibility retries. Preserve notification ID. No network send occurs in the business transaction.
5. Request handling sends to that customer's active connections. On receiving the notice, the frontend updates its inbox; the booking page fetches authoritative order state rather than treating a possibly older notification snapshot as current booking state.

EVENT starts from the dedicated PP event consumer and current Premium/favorite/timing checks; SUBSCRIPTION comes from its own business module. The WebSocket layer does not duplicate Kafka correlation, PP retry or the two-month scheduling logic.

`notification`, `notification_suggestion` and `core_outbox` remain the durable stores. Preserve a separate IN_APP/EMAIL identity: proposed unique `dedupe_key` includes customer, kind, immutable business outcome/favorite instance + version **and channel**, so email cannot suppress the in-app row. Exact outcome IDs must follow the agreed contract, not a newly generated retry ID.

No extra delivery table or durable browser ACK is proposed; the nullable publication timestamp above is the accepted schema change awaiting dictionary/ERD synchronization. For IN_APP, define `SENT`/`delivered_at` as completed best-effort delivery handling, not read/confirmed display. Offline means inbox-only success and no infinite outbox retry; retryable adapter failures follow bounded worker backoff, with exhausted work marked FAILED and retained for inspection. FAILED/SUPPRESSED are notification statuses, not nonexistent outbox status columns. Inbox visibility requires `channel=IN_APP`, non-null `published_at`, and the history policy; it does not require socket success. Published notices remain visible through push failures, subject to current visibility rules. `read_at` changes only through authorized REST mark-read of a visible notice.

For this single-process initial topology, run one non-overlapping IN_APP delivery worker; no invented lease/status columns are assumed. Proposed outbox mapping: `aggregate_type=NOTIFICATION`, `aggregate_key=notification_id`, `aggregate_version=1`, `event_type=SEND_IN_APP`; EMAIL uses a different event type. Select only `SEND_IN_APP` rows with `delivered_at IS NULL AND available_at <= now AND attempt_count < 5`. Keep the single worker non-overlapping through the bounded adapter call. **After a definitive attempt outcome**, atomically update attempt_count plus the outbox completion/retry fields and notification delivery_status in one short service transaction. Do not durably increment a final claim before doing the work: a crash at that point would exclude a still-PENDING notice forever. A crash before outcome commit leaves the row retryable; duplicate delivery with the same notification ID is expected. Thus five bounds recorded completed attempts, not every possible crashed network attempt.

Suggested retries are 1, 5, 15 and 60 seconds after the first completed retryable failure. (This is CP's internal outbox worker, not the CP–PP resend rule of 5 s then 1, 3 and 9 s agreed with Team 11.) A fifth retryable failure atomically records attempt_count=5, last_error and notification FAILED; retain the row for inspection and exclude it from automatic selection. Explicit operator replay can reset a reviewed row; no new notification ID is generated. Published inbox history remains visible independently of that failure.

For offline/suppressed/accepted handling, outbox `delivered_at` means the attempt workflow is finished; it does not certify browser receipt. Keep notification delivery_status consistent with that outcome. The worker never holds the business transaction open across network I/O. If future work needs parallel workers/replicas, it needs a separately reviewed claim/lease mechanism and fan-out, not this single-worker assumption.

The worker can crash after send but before marking completion, so duplicate frames are expected. A dropped frame while a socket stays open is also possible. The inbox is the recovery source; this plan does not claim exactly-once push or guaranteed browser delivery.

## 5. Reconnect and inbox consistency

Nhat Anh's socket service owns transport; notification hooks own state changes; UI renders view models. Auth module remains the sole writer of auth state. The inspected scaffold currently retries every close and treats `onopen` as connected; it must instead wait for `auth.ok` before reporting readiness or calling recovery.

Proposed recovery sequence on **every auth.ok**, including first connection:

1. Start buffering notification frames in a bounded buffer.
2. Request newest `GET /notifications?unreadOnly=false`; merge REST items and buffered frames by `notificationId`, then drain the buffer. Preserve a locally confirmed `readAt` against an older pushed snapshot; reconcile it on the next REST read. Reading a toast does not mark it read. For the bell, request `GET /notifications?unreadOnly=true` and use its filtered `total` on recovery, refresh and changes in visibility or read state. The unfiltered total counts all visible notices.
3. Paginate older history with the server cursor; use stable ordering `(created_at DESC, notification_id DESC)` and bind cursor to customer/filter. Document this tie-breaker/index refinement in #35. Do not assume UUID or timestamp is a gap-free commit sequence, or that the first page contains every missed item.
4. Reconcile the newest page and subscription on reconnect, foreground/focus, opening the inbox and explicit refresh. Coalesce overlapping triggers. Omit the fixed 60-second inbox poll in the first version. A lost frame on a healthy, continuously focused tab can remain unseen until the next trigger. Provide a visible refresh action and normal history pagination. Use authoritative `membershipTier` for eligibility, never a non-null `activeTo` (it remains populated after expiry). `activeTo` is date-only: use only a Premium-service-defined authoritative expiry instant/calendar boundary for a local expiry timer, never browser-local midnight. Until that boundary is agreed, retain a separate 60-second membership-only check while Premium content is visible, hide that content and invalidate the stale count if the check fails, and revalidate on return. This bounds stale display only when the browser runs the check and does not guarantee an exact expiry timer. At a known authoritative expiry boundary, hide EVENT view models immediately pending recheck. An inactive response purges EVENT payloads from cached pages/toasts and obtains filtered counts from the server. Replace authoritative visible-page state rather than only upserting, so newly hidden items disappear. This cannot erase information already received; it makes the current UI follow entitlement changes. Missed pushes for published notices remain retrievable, but this does not guarantee a toast for every notice created during a long offline period. Avoid absolute “nothing is missed” wording.
5. If the buffer fills or recovery fails, discard buffered display state safely and restart inbox synchronization with a visible retry state. Do not silently mark unread items as read or manufacture a total unread count from a single page.

Reconnect with bounded exponential backoff plus jitter (initial 1 second, cap 30 seconds). Reset backoff after 60 seconds authenticated stability, not each raw handshake. Pause while offline; reconnect on network recovery. For 4401 allow one refresh through the existing shared HTTP/auth coordinator across consecutive failed connections; reset this budget only after 60 seconds authenticated stability or explicit new login. Reconnect if refresh succeeds; a repeated rejection stops the loop and asks for sign-in. 4403/protocol errors stop automatic retries; limits/1011 use backoff; deliberate logout/unmount never reconnects. Background tabs may be throttled: heartbeat closure is recoverable, not proof of credential failure.

Close the old socket before replacing it after token refresh; stale callbacks must carry a generation ID and cannot update the new account's inbox. Guard in-flight inbox **and subscription REST responses** with the captured account/session generation and an entitlement epoch incremented on expiry, failed membership validation, logout or an authoritative Premium-state change. Discard older responses so they cannot repopulate EVENT data after it was purged; then reconcile using the current epoch. Confirmed re-subscription may reveal eligible published history, but cannot recreate a notice rejected before publication. Clear notification state on logout/account switch. Preserve payment idempotency keys and never issue payment/cancellation mutations from the socket callback.

## 6. Operating limits and deployment

Initial configurable limits to validate under load, not rubric-prescribed constants: auth deadline 5 seconds; heartbeat every 30 seconds with a 60-second response deadline; client frames max 16 KiB; server Notification max 64 KiB; send queue max 100 frames or 256 KiB per socket; send timeout 10 seconds; 5 active sockets per customer, 20 unauthenticated sockets per source IP, and 1,000 total per process. Apply handshake throttling and trusted-proxy IP extraction. Log bounded metadata/counters only. These controls and strict Origin checking address common WebSocket abuse risks [E3].

After auth, accept only one pong per outstanding server ping; close unsolicited or repeated control messages as protocol violations. Initial delivery must configure the server container's whole-message size limit (including fragmented messages), bounded parsing and send buffers; no unbounded fragmented-input path is allowed. **Later hardening:** a custom per-connection token bucket (proposed burst 5 frames, replenishment 1/second), 32 KiB/second input-byte cap and custom 5-second fragmented-assembly deadline. Those tuned controls and 4429 need separate implementation/load verification; they do not defer basic input bounds.

If a DTO exceeds the frame limit, do not truncate silently: retain the published inbox record, fail/log the push attempt with its ID and recover by REST. Slow clients are disconnected with a retryable failure and can resynchronize. Disable optional compression initially; pin/test proxy timeout above the heartbeat window. Container shutdown closes sockets, stops the single worker and leaves committed inbox/outbox work recoverable.

**Initial topology assumption: one CP backend process handles HTTP, sockets and delivery work.** This is compatible with a modular monolith and does not require putting both teams on one machine. Dockerize the CP app and infrastructure, and coordinate cross-machine CP–PP networking/Kafka placement with #38 and deployment owners.

Two backend replicas with process-local registries are **not** supported by this adapter: a worker on replica A cannot reach a customer attached to B. Sticky sessions alone do not fix that. Before enabling replicas, design/test shared fan-out or a broker relay with destination routing to all socket owners and defined failure semantics. Do not repurpose the CP–PP Kafka consumer group as fan-out: group load balancing is not delivery to every replica. Do not claim scalable replica delivery merely because the app is Dockerized.

Our M2 deployment target is the rubric's **Sufficient** level (everything in Docker on one or two machines, both portals calling each other's APIs), as agreed in the M2 plan. The Excellent level (microservices on two or more machines, API gateway, service discovery) is outside our Medium backend scope, so this one-CP-process design does not need to meet it.

## 7. Requirements, rubric and acceptance evidence

| Source/criterion | What this plan supports | Evidence still required |
|---|---|---|
| #42 acceptance | Endpoint, messages, token checks, one-customer pusher | Tai/Nhat Anh review and agreed interface/control messages. |
| CP-EVENT-M02/M03 | Event/location, top-two suggestions, city search link | End-to-end PP fixture then real PP demonstration, including fewer than two available suggestions. |
| CP-EVENT-U01/U02/U03 selected | Dedicated consumer → eligible favorite notice → live UI | Correlation/dedupe, immediate/ongoing and scheduled two-month cases; no claim that M1 bonus wording removes M2 scope. |
| Booking outcomes and emails | PP outcome becomes durable inbox/push; email remains separate | Accept/reject/cancel/payout cases; booking confirmation email and Premium-expiry email verified separately. |
| BE Medium / Architecture rubric Good | Interface + DTO boundaries, Request handling transport, layered modules | Code architecture tests/review and final C4 matching actual code. Kafka is not proof of Ultimo microservices. |
| UX/UI 6 points | Reconnect/loading/error states and usable inbox | Responsive desktop/mobile, accessible status text/live-region policy, deduplicated non-disruptive toast, retry and read controls; full heuristics/pattern assessment elsewhere. |
| Backend 6 / API Integration 2 | Auth isolation, DTO minimization and reliable persisted state | Executed failure/concurrency tests and real CP–PP integration; all selected features still need their own evidence. |
| Deployment 2 | Proxy WSS, Docker, explicit topology limitations | Reproducible deployment and network tests on agreed machines; not just localhost screenshots. |
| Teamwork 4 / Presentation 3 | Card/PR/reviewer handoffs and explainable tradeoffs | Actual GitHub contributions/reviews, declaration and technical explanation by each member. No marks guaranteed by a plan. |

Acceptance tests for implementation:

- Browser handshake plus first-frame authentication; invalid Origin, missing/expired/revoked JWE, wrong role, timeout, oversized/binary/unknown frames rejected with zero business data sent.
- Two customers plus independent device sessions: only intended customer's sessions receive the DTO. Tampered recipient/subscription requests cannot redirect it. Same-browser multi-tab coordination is later.
- Expiry/logout/auth-version/key retirement and Redis/DB outage block subsequent sends; no retry storm or stale-account callback updates.
- Race removal, cancellation, version changes and expiry against save. Verify a stale PP response cannot publish for a rescheduled favorite. A later skipped push preserves history. Inactive Premium hides EVENT pages, counts and mark-read access. Recheck on renewal and verify standard customers still receive BOOKING notices.
- Start the Spring context with exactly one active pusher (stub or live) and circular references disabled. Queue an EVENT, remove the favorite before send, then verify no frame is sent. Simulate an eligibility outage and verify 1011 with no payload.
- Mixed success across independent device connections uses the defined aggregate outcome; oversized whole messages (including fragmented messages) stay bounded; consecutive 4401 failures consume only one refresh budget. Custom rate/assembly-limit tests accompany later hardening.
- Transaction rollback sends nothing; committed notice + outbox survive process restart; duplicate worker delivery yields one UI item; disconnected/slow customer can recover through inbox. Crash before/after the fifth outcome commit must leave either retryable work or consistent FAILED evidence, never an excluded PENDING row.
- Lose a frame without disconnecting and recover it on inbox open, explicit refresh or focus. Verify no fixed inbox poll, a separate membership check until the authoritative boundary exists, first connect, reconnect during fetch, more than one page offline, stable ties and read-state races.
- Real PP receptionist accept/cancel leads to CP notice; Stripe completion alone does not incorrectly display receptionist acceptance. Cancellation/payout statuses remain separate.
- Event content includes required fields and correct city link; no HTML injection or untrusted external redirect. Screen-reader announcements and mobile layout tested.
- Proxy upgrade, heartbeat, graceful restart, recipient isolation and basic connection/message/queue limits are required tests. **Later measurement proposal:** healthy staging p95 commit-to-visible <2 seconds at 100 connected clients. It is not an initial acceptance gate or a measured outcome.

## 8. Handoff and source record

Tai has accepted the publication column and same-core transaction boundary; Nhat Anh's frontend review remains pending for first-frame auth, full DTO/control messages, close codes, port outcomes, the proposed eligibility interface, EVENT history, recovery and single-process topology. Edward reviews reliance on #40 refresh handling. The contract-sync PR adds `notification.published_at` beside `delivery_status` in dictionary §8; Tai updates the ERD drawing. Initial control messages/codes and the reserved later 4429 must be distinguished. #35's logging-only stub remains until the real channel exists. Merge to `dev`, then follow Review → Staging → Deployment → Done with N/A evidence for this document-only card; runtime work needs actual deployment checks.

Baseline rechecked: `origin/dev` at `10f89a7` on 13 December 2026, Tai's accepted changes at `a804cf4`, and #40 revision `a8d6ff5`. The frontend skeleton is now merged on `dev`; its native socket client still needs this protocol. No runtime verification is implied. Sources:

- [Internal contract §9](../../api-contract/Team12_API_Contract_Internal.md): endpoint, envelope, Notification fields and email policy.
- [Component write-up §2.4/2.5 and Events & notifications](../../diagram/m1_diagram/BE%20docs/BE-component-diagrams.md): transport ownership, committed outbox and existing M1 flow.
- [Data dictionary §8](../../diagram/m2_diagram/ERD%20docs/CP-data-dictionary.md): channel, status, favorite reference, snapshots and recipient.
- [CP SRS v1.2](../../milestone%20requirement/CustomerPortalSRS_v1.2.md), event eligibility/content and booking requirements; [Common v1.1](../../milestone%20requirement/CommonRequirements_v1.1.md), BE-M01–M06 and DEP-M01/M02.
- M2 rubric pasted by Minh in this conversation: 6/7/6/4/2/2/3 points; plan mapping above is interpretation, not lecturer approval.
- [#35](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/35), [#42](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/42); frontend `shared/socket/socketClient.js`, `shared/config/apiPaths.js` and auth coordinator at the scaffold commit.
- [E1 — MDN WebSocket constructor](https://developer.mozilla.org/en-US/docs/Web/API/WebSocket/WebSocket): browser API boundary.
- [E2 — Spring WebSocket server API](https://docs.spring.io/spring-framework/reference/web/websocket/server.html): handlers, origins and concurrent-send considerations; use the version compatible with Tai's pinned Boot build.
- [E3 — OWASP WebSocket Security](https://cheatsheetseries.owasp.org/cheatsheets/WebSocket_Security_Cheat_Sheet.html): authentication, Origin, limits and safe logging. Consulted 11 December 2026.

No RentXE access, runtime changes, Google configuration or shared contract/diagram edits were performed for this plan. External guidance informs the choices; it does not prescribe this exact wire protocol or prove it works.
