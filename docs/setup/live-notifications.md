# Live notifications integration draft

Based on the [connection plan](../security/42-websocket-plan.md) and [internal contract](../api-contract/Team12_API_Contract_Internal.md). Native JSON WebSocket, one backend JVM. The Spring profile `live-notifications` selects the primary NotificationPusher without editing the notification team's logging fallback. No external service or credential is provisioned.

## Reproduce

Run `./mvnw -Dtest=NotificationSocketTest test` from backend with JDK 25 and Docker. Use mvnw.cmd on Windows. The test starts the embedded Tomcat server, PostgreSQL 17, Auth Redis and JDK WebSocket clients. It supplies session fixtures and a controlled NotificationPushEligibility. It invokes the internal pusher directly. This is not a test of the notification worker, a real favourite, email, or a browser page.

In infra, add `-f compose.live-notifications.yml` after `-f docker-compose.yml` for a dedicated local run. It selects only this profile. Select combined profiles explicitly if testing other drafts. Use the configured CP_BROWSER_ORIGIN, with nginx forwarding /ws/ without stripping it. For deployment terminate TLS at the trusted proxy and ensure it securely communicates the original scheme to the backend. The local HTTP nginx template alone does not provide WSS. Do not enable a dev identity in place of a real session.

## Handoff

1. The client connects to /ws/notifications on the portal origin. Send one text frame with type auth and the in-memory accessToken within five seconds. No URL credentials, refresh cookie authentication, client-selected destination or subprotocol. Wait for auth.ok. Answer each JSON ping with a single JSON pong.
2. #88 supplies NotificationPushEligibility and dispatches committed IN_APP NotificationView objects with the persisted recipient. EVENT is rechecked at send time. False suppresses that event. An absent or failed eligibility check closes the affected connection with 1011. Publishing, durable retries, email and inbox reads remain in Notification. Use exactly one primary pusher when retiring the logging stub.
3. The adapter checks live family, role, version, revocation and expiry. Local logout closes that family after SQL commit. Other changes are detected at the next send or heartbeat. A frame already in flight cannot be recalled. The CP access key is static per process. Restart with new keys closes old sockets.
4. ACCEPTED means queue admission on at least one socket. OFFLINE means the user has no active socket. RETRY signals a technical failure before admission. There is no guarantee of delivery or browser display. Reconcile the inbox from REST after auth.ok (including reconnect), on focus, when opening it and on manual refresh. The 60-second periodic check is for membership only. Deduplicate by notificationId and use REST to mark read. Private close codes 4401, 4403 and 4408 follow the plan. Refresh only via HTTPS, then reconnect with a fresh token.
   - #129 assigns 4410 to a missed JSON pong. Use bounded backoff and jitter, no token refresh just for this timeout. The authenticated connection closes after the pong window, which begins when a ping is sent.
   - A connection admitted during a capacity race or over the per-customer cap closes with temporary 1011. The ordinary pre-upgrade limit returns HTTP 429. Reserve 1008 for invalid protocol (stop), 1009 for oversized input, and leave 4429 unused.
   - The writer checks event eligibility again after the second session check. These are separate observations. Changes after the last check and frames already sent cannot be recalled. No database lock is held across a network write.
5. Limits are per process. A connection has one writer, 100 queued messages or 256 KiB, 64 KiB per outgoing notice, 16 KiB per incoming frame and a ten-second delivery deadline. Heartbeat defaults to 30 seconds with a 60-second response window. A single backend admits up to 1,000 sockets, five per customer and 20 pending per source. Handshake attempts are limited to 40 per minute per source. Closed connections keep their admission slot until outstanding work returns. Compression is disabled. Set the [Tomcat blocking write timeout](https://tomcat.apache.org/tomcat-11.0-doc/web-socket-howto.html) on the native session in addition to the application deadline. These limits require load testing.

## Integration still required

The adapter depends on the #88 worker to deliver committed rows. Verify with the full booking stack and the #130 browser UI after the dependency PRs merge. Include a confirmed order, a rejected cancellation and checking the persisted notificationId on reconnect. Verify lost connection recovery, slow browser handling, TLS/proxy headers and actual deployment limits. Multi-node fan-out and cross-tab refresh are outside this draft. See the [Spring WebSocket reference](https://docs.spring.io/spring-framework/reference/web/websocket/server.html) and [OWASP WebSocket guidance](https://cheatsheetseries.owasp.org/cheatsheets/WebSocket_Security_Cheat_Sheet.html).

Prepared with AI assistance for review.
