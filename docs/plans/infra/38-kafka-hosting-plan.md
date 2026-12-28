# #38 — Connecting Customer Portal to Team 11's Kafka broker

**23 December 2026 · Hosting decision.** Team 11 runs the shared Kafka container for the joint test and demo. CP connects to the address Team 11 advertises on TCP 9092. The connection goes over **Tailscale** (Team 11's answer of 28 Dec); one local network is the backup. Each team develops on a separate local broker. No joint connection has been verified.

[Card #38](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/38) · Minh records the CP setup, Tài reviews. See [Team 11's answers and redacted Compose example, 21 Dec](../../archive/team11/team11-qna-questions-note.md), [CP's replies, 22 Dec](../../archive/team11/team11-qna-replies.md) and [Sprint 4 planning, 23 Dec](../../meeting-minutes/sprint%20planning%20%234%20(23-12).md). Section 8 separates those decisions from the details still needed on test day.

## 1. Which environment to use

| Environment | Route | What a pass proves |
| --- | --- | --- |
| Sprint 3 | CP → in-process PP stub | CP behaviour with a local response |
| Sprint 4 development | CP → local Docker Kafka → [fake PP](39-fake-pp-responder-plan.md) | Local message handling and recovery |
| Joint test and demo | CP and real PP → Team 11's Kafka, fake PP off | Only the exchanges actually observed on the shared broker |

All calls **between portals** use Kafka in both directions (D1). Team 11's Catalogue side agreed on 28 Dec; for booking outcomes and payouts their Booking side still has to say yes. No partner REST URL or `X-Service-Auth` is needed. The browser calls its own backend. Keep browser tokens out of Kafka. The Stripe webhook remains separate.

## 2. Broker and owners

Team 11's example uses `confluentinc/cp-kafka:8.3.3` with one KRaft broker/controller, no ZooKeeper, `kafka_data` mounted at `/var/lib/kafka/data`, replication factor 1 for internal offsets and transaction state, and 168 hours of log retention. Match the version locally. Verify the running settings at the joint test. A host or disk failure can interrupt both teams.

- Team 11 supplies the running host, listener, separate application logins and permissions. Ask for the operator and a fallback contact for the session.
- Minh checks the CP backend container. Team 11 checks its PP clients. Tài coordinates the protocol in [#37 / PR #66](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/66).
- Give the local fake PP only local credentials and a local endpoint. Stop it before the joint test. Keep other development clients out of the shared consumer groups.

## 3. Reachability and client settings

| Context | Address | Check |
| --- | --- | --- |
| CP backend on another host or in its Docker network | `<Team-11-host>:9092` | The HOST listener advertises `KAFKA_PUBLIC_HOST` with port 9092 |
| PP on the broker's own Docker network | `kafka:29092` | DOCKER listener only on that network |
| Controller | `kafka:9093` | Internal KRaft traffic only |

Team 11 sets `KAFKA_PUBLIC_HOST` to the reachable broker host. A default of `localhost` sends a remote client back to itself. From the actual CP container, connect to the bootstrap address, fetch broker metadata and use the returned address to send and read. A TCP probe alone misses a wrong `advertised.listeners` value.

**Tailscale (Team 11's answer, 28 Dec).** We connect to their broker over Tailscale. Team 11 invites CP's machine to its network, or shares the broker machine, and sets `KAFKA_PUBLIC_HOST` to a Tailscale address that also works from the CP container. An IP address is safer than a name there. Check the metadata and one round trip first. If Tailscale fails on the day, use one local network and change the advertised address and the bootstrap setting together. Nothing has been tested yet.

| Client property | Team 11 development broker today (A2–A3) | Planned TLS listener |
| --- | --- | --- |
| `bootstrap.servers` | `<Team-11-host>:9092` | Confirm address before switching |
| `sasl.mechanism` | `SCRAM-SHA-512` | `SCRAM-SHA-512` |
| `security.protocol` | `SASL_PLAINTEXT` | `SASL_SSL` |
| Trust | Controlled test network and synthetic data only. Payloads lack Kafka transport encryption. | Trust Team 11's CA and verify the certificate covers the advertised hostname or IP |

Use the HOST listener mechanism in A2 even though the appendix uses PLAIN internally. Supply login values privately through runtime configuration. Keep passwords, JAAS contents and keys out of Git, screenshots and logs. Apply the same client settings to admin, producer and consumer. Do not disable hostname checks or silently downgrade when TLS fails.

## 4. Topics, identities and retries

Auto-creation is off. Use **one partition per topic** through the interview (A5–A7). Team 11 provisions six shared topics. CP explicitly creates `cp.events` at backend startup with the permission granted by Team 11. If it exists, check its settings. The creator can differ from the writer.

| Topic | Created by | Writer → reader | Purpose |
| --- | --- | --- | --- |
| `pp.requests` | Team 11 | CP → PP | Catalogue, quote, booking, cancel, eligibility, event request |
| `pp.responses` | Team 11 | PP → CP | Replies except event notifications |
| `booking.outcome` | Team 11 | PP → CP | Booking outcome |
| `payout.status` | Team 11 | PP → CP | Return payout |
| `cp.requests` | Team 11 | PP → CP | Rating requests |
| `cp.responses` | Team 11 | CP → PP | Rating replies and outcome/payout acknowledgements |
| `cp.events` | CP | PP → CP | Sole answer to `event.favorited` |

CP's planned Partner client connects on behalf of CP modules and may use `sea-cp` or a group starting with `sea-cp.`. PP uses **two groups**, `sea-pp.catalogue` and `sea-pp.booking`, so both services receive the stream and can select the operations they handle. One shared group would distribute messages between them. Check topic and group ACLs with the actual application logins. The redacted appendix shows PP's existing setup before these shared resources were added.

Use the Q&A (A7, A9–A12) and the [contract](../../api-contract/Team12_API_Shared_Rules.md) when testing. [Team rules §8](../../team-rules.md#8-kafka-and-team-11) and #66 say the same (28 Dec). The dated answers above take precedence over the older setup notes for this handoff.

- Key by `cpOrderId` for booking creation, cancellation, outcomes and payouts, `bookingRef` for eligibility, `eventId` for events and `providerId` for a single rating request. Use `correlationId` for quotes and other operations. For 1–50 providers in one rating request, the key is also `correlationId`, and the whole request fails if one provider cannot be read (F3, agreed 28 Dec).
- Wait 5 s, then resend up to three times at 1, 3 and 9 s intervals with the same `messageId` and `correlationId`. The browser's 5 s search, rooms or quote deadline ends independently.
- Drop unanswered catalogue, eligibility and rating reads after those retries and ignore late read replies. PP runs catalogue and eligibility reads again. CP returns its stored rating reply. A new read after a received answer uses fresh IDs.
- Keep booking, cancel, outcome, payout and event messages. Retry every 60 s for up to one hour, then involve both teams. **Quote creation** is not in this window (corrected 25 Dec): CP stops after the three resends, because the customer has already been told to try again. PP still saves its quote replies (A11), so a resend gets the same quote. A late reply does not authorise a new purchase.
- For changes, retain the request ID, body hash and reply for at least seven days. Replay the saved reply for a duplicate. Keep the first result on a conflicting body and reject the conflict with `INVALID_REQUEST`. For an event already in progress, PP ignores the extra copy. Its sole reply is `event.notification` on `cp.events`. CP accepts it even after one hour because PP may still be waiting for ratings.
- For an identical outcome or payout, acknowledge `recorded: true` with `duplicate: false` first and `duplicate: true` on a repeat. Quarantine conflicting data for the same outcome ID and return `INVALID_REQUEST`. Track booking and payout versions separately because the topics can arrive in either order.

## 5. Operations and recovery

Before the session, identify the operator, confirm free disk space and retain the same cluster ID and data volume across restarts. Check broker metadata, topic descriptions, consumer lag and application readiness separately. On failure, record the operation, IDs, timestamps and observed result. A timeout can follow a committed booking. Reconcile by the original IDs before issuing new work.

For a controlled restart, ask the operator to stop and start with storage retained. Recheck topic data, committed offsets and unresolved commands on both sides. Leave shared topics, offsets and volumes intact. A persistent volume helps with a restart. It does not protect against disk loss or guarantee exactly-once SQL or payment effects.

## 6. Joint test checklist

Run the joint test **as soon as both sides are ready** (our reply to A4, 24 Dec). Team 11 agreed to one session by **31 December**, and tells us when its side is ready.

| Target | Steps | Evidence to keep |
| --- | --- | --- |
| As soon as the address and logins arrive | Check §3 from both containers as soon as the host, logins, permitted groups and temporary topic are available. Business topics and booking handlers can follow. | Environment, date, reachable metadata, protocol and principal roles with secrets omitted |
| Same connection session | Team 11 creates temporary `test.cp-pp` for both logins (A15). Use approved groups, separate per side. Start both consumers first. Send a unique CP marker, have PP read it and return a distinct matching marker. Verify the reply at CP. | Both received IDs, directions, partitions and offsets. Reading one's own marker is insufficient. Team 11 removes the test topic and its temporary grants afterwards. Leave application permissions intact. |
| Before business tests | Check the seven topics, partition counts, effective group and topic permissions in §4. Confirm CP can create `cp.events` explicitly and start again with it present. | Topic descriptions and ACL checks using the separate application identities |
| As soon as both sides are ready | With B1 UUIDs and integer USD cents, verify the quote snapshot fields against PP's reply (F1). Run quote → booking → PP approval → outcome → CP acknowledgement. Also try PP rating → CP reply and CP event request → PP notification. | Correlated request and reply IDs, final business state, duplicate with no second booking, a late event and independent payout handling |
| After the business tests | Fix, repeat failed checks and record outstanding gaps. Run the controlled restart with the operator's agreement. | Before/after evidence, remaining owner and retest date |

## 7. Scope and evidence

This decision covers the host, connection method and ownership for #38. Tài's review and the team workflow still apply. A real session needs the endpoint, credentials and a confirmed time. TLS also needs the CA and valid listener certificate. The transport and business checks in §6 are separate from reviewing this document.

For the M2 deployment report, record which physical machines or VMs actually ran each component. A separate container alone cannot demonstrate a dedicated Kafka machine. CP's backend remains a modular monolith with Kafka integration. No high-availability or distributed microservice deployment is claimed.

## 8. Agreement record

| Item | Decision and follow-up |
| --- | --- |
| Host and access (A1, A3, D1) | Team 11's Docker broker over Tailscale (28 Dec), HOST TCP 9092. Internal DOCKER 29092 and controller 9093. Team 11 sends the advertised address before testing and any demo change. One local network is the fallback. Neither is tested yet. |
| Version and data (A2, appendix) | `confluentinc/cp-kafka:8.3.3`, combined KRaft, `kafka_data:/var/lib/kafka/data`, 168 h in the sample. Verify actual retention, machine placement, restart and operator availability. |
| Login (A2, A3, A13) | SCRAM-SHA-512. Current development protocol SASL_PLAINTEXT. Planned SASL_SSL, CA pending. Team 11 supplies separate credentials privately. |
| Provisioning and groups (A5–A7, A15) | Six topics by Team 11, one by CP. One partition each. §4 lists permissions and groups. Team 11 provides temporary bidirectional `test.cp-pp`. Check provisioned ACLs during §6. |
| Delivery (A9–A12) | §4 records retries, per-operation replay, the late-event exception and separate versions. [#66](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/66) and [#116](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/116) record the details; #116 is merged. F3 agreed 28 Dec. |
| Coordination (A4) | Tài and Minh coordinate CP. Team 11 tells us when it is ready, and who the operator is. Test as soon as both sides are ready, by 31 Dec as agreed in A4. No joint transport, TLS, application or restart results yet. |
| Review | [PR #98](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/98) into `dev` for Tài's review. Record feedback there. |
