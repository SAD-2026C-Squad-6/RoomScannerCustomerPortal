# Live notifications (#129)

Based on the [connection plan](../plans/security/42-websocket-plan.md) and [internal contract](../api-contract/Team12_API_Contract_Internal.md). Native JSON WebSocket, one backend JVM. Exactly one component implements the active `NotificationPusher` port in each configuration. With the `live-notifications` profile, `NotificationSocket` handles delivery. Otherwise, `InboxOnlyPusher` returns `OFFLINE` because no socket endpoint is registered. The REST inbox already holds the notice. This completes the in-app job without a retry loop or logging the notice. No external service or credential is provisioned.

## Reproduce

Run `./mvnw "-Dtest=InboxOnlyPusherTest,NotificationSocketTest,SocketCapacityTest,SocketTransportTest,NotificationDeliveryTest" test` from backend with JDK 25 and Docker. Use mvnw.cmd on Windows. The test starts the embedded Tomcat server, PostgreSQL 17, Auth Redis and JDK WebSocket clients. It uses session fixtures. The two EVENT delivery tests use the real eligibility service. Separate fault tests stub specific calls to the same service.

The booking integration test starts at `NotificationApi.notifyBookingOutcome` with an order fixture. It rolls back the first transaction, then commits the same cancellation twice. The test switches off the delivery timer and invokes the real #88 worker through `deliverPending` so it can control commit order. It checks one durable notice and one outbox completion, delivery to the owning socket, and the same ID in the authenticated REST inbox. The other signed-in customer receives no frame. A cancellation by the hotel differs from a refused cancellation request, which keeps the original booking status.

## Check EVENT delivery after a change

`realWorkerDeliversAnEligibleEvent` saves a Premium subscription, a favourite and a suggestion. The worker delivers the saved ID over an authenticated socket. In `removedFavouriteIsRecheckedBetweenEnqueueAndSend`, a latch pauses the socket after its first eligibility check. The test commits a favourite removal and resumes the sender. A booking frame placed behind the EVENT must be the next frame received. This checks that the final eligibility check drops the EVENT while leaving the socket usable. The stored notice and completed job remain. Neither test needs a live PP or an email provider.

## Choose the Docker setup

The default `docker compose up` from `infra` runs the REST inbox only. The socket endpoint is absent, so a browser attempting a WebSocket upgrade can receive 404 and keep reconnecting. A healthy HTTP endpoint alone says nothing about live delivery.

- **Full demo or joint test.** Follow the [full stack guide](full-stack.md) for the broker and seed settings. The `compose.full.yml` overlay already includes `live-notifications`, `reviews` and `test-data`. Adding the socket overlay on top would replace that list.
- **Socket-only local check.** From `infra`, with the normal local settings, run `docker compose -f docker-compose.yml -f compose.live-notifications.yml up -d --build --wait`. This selects only the live profile. Use an activated customer on that stack. Use the integrated #130 browser client or a WebSocket client that implements the auth frame below. The backend branch alone does not add the browser client. Verify the upgrade on `/ws/notifications` followed by `auth.ok`. Verify that a new eligible notice matches its REST inbox ID. Keep auth frames out of screenshots.

## Proxy and deployment

Use the configured CP_BROWSER_ORIGIN, with nginx forwarding /ws/ without stripping it. For deployment terminate TLS at the trusted proxy and ensure it securely communicates the original scheme to the backend. The local HTTP nginx template alone does not provide WSS. Putting TLS in front of its port 80 still makes nginx overwrite X-Forwarded-Proto with http. For deployment, terminate TLS on the direct trusted proxy, overwrite the scheme header with one https value and restrict direct backend access. Verify an accepted Upgrade through that proxy and rejection from an untrusted peer. Never pass arbitrary client-supplied forwarding headers. Do not enable a dev identity in place of a real session.

## Handoff

1. The client connects to /ws/notifications on the portal origin. Send one text frame with type auth and the in-memory accessToken within five seconds. No URL credentials, refresh cookie authentication, client-selected destination or subprotocol. Wait for auth.ok. Answer each JSON ping with a single JSON pong.
2. #88 supplies NotificationPushEligibility and dispatches committed IN_APP NotificationView objects with the persisted recipient. EVENT is rechecked at send time. False suppresses that event. An absent or failed eligibility check closes the affected connection with 1011. Publishing, durable retries, email and inbox reads remain in Notification.
3. The adapter checks live family, role, version, revocation and expiry. Local logout closes that family after SQL commit. Other changes are detected at the next send or heartbeat. A frame already in flight cannot be recalled. The CP access key is static per process. Restart with new keys closes old sockets.
4. ACCEPTED means queue admission on at least one socket. OFFLINE means the user has no active socket. RETRY signals a technical failure before admission. There is no guarantee of delivery or browser display. Reconcile the inbox from REST after auth.ok (including reconnect), on focus, when opening it and on manual refresh. The 60-second periodic check is for membership only. Deduplicate by notificationId and use REST to mark read. Private close codes 4401, 4403 and 4408 follow the plan. Refresh only via HTTPS, then reconnect with a fresh token.
   - #129 assigns 4410 to a missed JSON pong. Use bounded backoff and jitter, no token refresh just for this timeout. The authenticated connection closes after the pong window, which begins when a ping is sent.
   - A connection admitted during a capacity race or over the per-customer cap closes with temporary 1011. The ordinary pre-upgrade limit returns HTTP 429. Reserve 1008 for invalid protocol (stop), 1009 for oversized input, and leave 4429 unused.
   - The writer checks event eligibility again after the second session check. These are separate observations. Changes after the last check and frames already sent cannot be recalled. No database lock is held across a network write.
5. Limits are per process. A connection has one writer, 100 queued messages or 256 KiB, 64 KiB per outgoing notice, 16 KiB per incoming frame and a ten-second delivery deadline. Heartbeat defaults to 30 seconds with a 60-second response window. A single backend admits up to 1,000 sockets, five per customer and 20 pending per source. Handshake attempts are limited to 40 per minute per source. Closed connections keep their admission slot until outstanding work returns. Compression is disabled. Set the [Tomcat blocking write timeout](https://tomcat.apache.org/tomcat-11.0-doc/web-socket-howto.html) on the native session in addition to the application deadline. These limits require load testing.

## Rehearse a booking and a refused cancellation

Use a disposable seeded stack with #152, local Kafka, the Kafka partner client and the normal delivery timer. Use a fresh pending B6 and a signed-in A1 session. Keep the test separate from Team 11's broker. Follow the [external contract](../api-contract/Team12_API_Contract_External.md) for the envelopes.

1. After `auth.ok`, send a version 2 confirmation for B6 on `booking.outcome`. Reuse its original payment reference. Repeat the outcome with the same `outcomeId` and another message ID. Expect one in-app notice, status `SENT` and the same `notificationId` on the socket and in the REST inbox.
2. Reconnect and read the saved notice. Send `POST /orders/{orderId}/cancel` before check-in. After HTTP 202, simulate the partner declining that command with `CANCELLATION_CLOSED` on `pp.responses`. Use the request correlation ID as the key. Repeat the reply.
3. Expect one additional in-app notice keyed by `CANCEL_REFUSED:{commandId}` for this customer. The booking remains `CONFIRMED` while `cancellationStatus` is `REJECTED`. Compare the second ID over both channels and verify logout closes the connection with 4401.

This passed through nginx with a JDK socket and simulated partner messages on 28 Dec. It exercised the actual worker and local Kafka. The separate email job was pending with SMTP disabled. Recheck on integrated dev with the #130 browser and Team 11. Verify late events after Premium expiry, lost connection recovery, slow browser handling, TLS/proxy headers and actual deployment limits. Multi-node fan-out and cross-tab refresh are outside this single-process design. See the [Spring WebSocket reference](https://docs.spring.io/spring-framework/reference/web/websocket/server.html) and [OWASP WebSocket guidance](https://cheatsheetseries.owasp.org/cheatsheets/WebSocket_Security_Cheat_Sheet.html).

Prepared with AI assistance for review.
