# #38 — Shared Kafka hosting proposal

**21 December 2026.** Team 11 will host the demo broker on the LAN. Development uses separate local brokers. The shared session still needs an address, port, SASL mechanism, TLS decision and test date. The public host and 18/21 December setup and test dates from the earlier proposal have been retired.

[Card #38](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/38) belongs to Minh, with Tài reviewing. The [17 December meeting](../meeting-minutes/internal%20meeting%20%238%20%2817-12%29.md) resolves the misleading SCRAM/TLS wording in the earlier proposal. Use [Team 11's answers](../team11-qna-questions-note.md) for the agreement record in §8. No shared connection has been tested.

| Phase | Backend route | Evidence to collect |
| --- | --- | --- |
| Sprint 3 | CP calls the in-process PP stub | Local API behaviour only |
| Sprint 4 development | CP uses a local Docker broker with the [fake PP](39-fake-pp-responder-plan.md) | Local message exchange and replay tests |
| Joint test (date pending) and demo | CP and real PP use Team 11's LAN broker, fake PP disabled | Metadata from both containers, authorised round trips, then a booking outcome |

## 1. Existing decisions and scope

- CP remains a Spring Boot modular monolith, with Medium frontend/backend and the selected Kafka integration. Sharing Kafka does not change the backend to microservices.
- Team 11 hosts the shared integration broker for the joint session. Their operator and machine are still pending.
- Tài owns the topic and message freeze in [#37](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/37). Keep the [agreement](../api-contract/PP-Agreement/CP-PP-Agreement.md) and [external API](../api-contract/Team12_API_Contract_External.md) aligned with the answers when finalised. These operational notes do not amend the contract.

## 2. Recommended hosting arrangement

**Local proposal.** Use one Dockerized Apache Kafka broker in KRaft combined broker/controller mode with a persistent volume. Ask Team 11 for a redacted Compose example (A3) before choosing the exact version. Their actual image, network and storage settings remain theirs to confirm.

Combined mode keeps a small development deployment manageable. It is not a high-availability cluster. A single broker/controller or its disk going down interrupts both teams. Persistent storage helps a normal restart; it does not protect against loss of that machine. Apache documents this development trade-off in its [KRaft guidance](https://kafka.apache.org/41/operations/kraft/).

If Team 11 cannot host, fall back to one nominated machine with Docker and a stable private address, agreed working hours and sleep disabled during integration sessions. Record this as the selected fallback, including its availability limitation. Do not describe a second container on the same machine as a separate VM.

| Responsibility | Proposed assignment, pending acceptance |
| --- | --- |
| Decide host and primary/backup operators | Team 11 hosts the demo and names the operators |
| Configure broker, storage, network and access | Team 11 operator |
| Verify CP host and backend-container connectivity | Minh |
| Verify PP host and backend-container connectivity | Named Team 11 representative |
| Freeze topic provisioning/envelopes with Team 11 | Tài, #37; Minh reviews |
| Record agreed endpoint and runbook in both repos | Each team's integration owner |

Use the official JVM `apache/kafka` image. At implementation, choose one supported version compatible with both teams' clients, pin its exact tag/digest and record it in section 8. The [Apache Docker guide](https://kafka.apache.org/41/getting-started/docker/) is the image reference; its versioned examples are not a mandate to upgrade either team's dependencies. Do not use a floating `latest` tag in the submitted deployment.

## 3. Network and client configuration

Proposed private client port: **TCP 9092**. Proposed controller port: **TCP 9093**, internal to the broker container/network only. Publish only the client port, and permit access from the agreed LAN. Do not publish the controller port or route it through an HTTP gateway.

| Caller | Bootstrap and advertised address |
| --- | --- |
| CP backend on a developer host | `<pp-broker-address>:9092` |
| CP backend inside Docker | Same address, resolvable/reachable inside that container |
| PP backend on a host or inside Docker | Same address, tested from both contexts |
| Browser/frontend | No direct Kafka connection; it calls its own backend |

`listeners` is where Kafka binds; `advertised.listeners` is the address it returns in metadata. Bootstrap success alone does not prove the returned address works. The advertised client address must not be `localhost`, `0.0.0.0` or a Docker service name that the other team's machine cannot resolve. For the joint session, use the LAN address and port supplied by Team 11. Check that LAN client isolation does not block the two machines. If an extra internal listener is later needed, document and test its distinct port/address separately. See [Apache listener configuration](https://kafka.apache.org/41/configuration/broker-configs/#advertised.listeners).

### Information to collect before connecting

| Source | What to record | What to verify |
| --- | --- | --- |
| A1–A3 | Reachable LAN host, client port, image and advertised listener | Both backend containers can use every address their metadata returns |
| A2, A6, A13 | SASL mechanism, whether TLS is used, CA delivery if needed, principal and ACL owners | CP and PP use separate logins with the agreed topic and group permissions |
| A4, A15 | Time, contacts, permitted test topic and groups | Exchange a disposable message in both directions before testing the booking path |

The teams have agreed on a SASL login. Do not preselect a SASL variant, TLS mode or certificate requirements on Team 11's behalf. If TLS is used, verify the advertised hostname or IP against the server certificate. Keep credentials out of Git, meeting notes and evidence. Exchange them privately. Use separate credentials and endpoints for local development and the joint session.

For Kafka use broker principals and topic/group permissions. The proposed REST credential (`X-Service-Auth`, question C4) is separate from Kafka login. Never forward an end user's bearer token to the broker. An ACL that covers only requests and replies will miss events or acknowledgements. Check every direction below with Tài before the session.

## 4. Topic provisioning and isolation

These names, directions and creators are already in the typed contract. The central host operator can run provisioning on behalf of each team; logical ownership stays unchanged.

| Topic | Producer → consumer | Contract creator |
| --- | --- | --- |
| `pp.requests` | CP → PP | PP |
| `pp.responses` | PP → CP | PP |
| `booking.outcome` | PP → CP | PP |
| `payout.status` | PP → CP | PP |
| `cp.requests` | PP → CP | CP |
| `cp.responses` | CP → PP, including booking/payout acknowledgements | CP |
| `cp.events` | PP → CP, `event.notification` | CP |

Do not add the historical `rs.*` prefix or reverse `cp.events`: CP creates it, PP publishes to it. Keep `schemaVersion`, `messageId`, `correlationId`, `operation`, `source`, `target`, `sentAt`, `data`, response fields as specified by K2–K3.

Proposed initial provisioning: one partition per topic, replication factor 1, minimum in-sync replicas 1; explicit topic creation by the operator. For a single broker, set internal offset-topic replication to 1; if Kafka transactions are used, their internal replication/minimum ISR must also fit one broker. These are development limits, not fault-tolerance claims. [Apache broker configuration](https://kafka.apache.org/41/configuration/broker-configs/) documents these settings.

One partition limits parallel throughput but reduces initial routing complexity. There is still no ordering guarantee **between** `booking.outcome` and `payout.status`; existing per-order versions and separate booking/payout last-applied versions remain necessary. Partition keys and any future partition-count change belong in #37.

Use stable, distinct consumer groups for the CP and PP logical consumers. Agree exact group names and ACL prefixes in #37. Instances in the same group share consumption; unrelated developer instances must not join the integration group's consumers and steal replies. Separate groups alone do not isolate writes: a local fake PP must use a different broker/environment from the real integration broker and receive no integration credentials. Check the resolved configuration at startup; the fake profile should reject an integration endpoint. These are controls to implement in #39, not existing safeguards. Run one nominated CP instance and one PP instance for initial integration; later replicas require a reviewed durable reply-correlation strategy.

Propose seven-day delete retention for development topics, with disk usage monitored and a capacity limit documented before startup. This is an operational proposal, not a business recovery guarantee: account for bounded storage, segment deletion delay and a test dataset size. Do not use compaction for request/reply channels. Agree retention/replay expectations in #37; application deduplication and reply-replay records have their own retention needs.

Producer `acks=all` and idempotence are proposed client defaults. They do not make a one-replica broker survive host loss or prevent repeated business work across application retries. [Apache producer settings](https://kafka.apache.org/41/configuration/producer-configs/) explain these producer guarantees. CP's `kafka_request` has no stored reply body and does not itself implement receiver replay.

**Recorded K3 agreement (11 December).** The [agreement](../api-contract/PP-Agreement/CP-PP-Agreement.md) sets a five-second wait and up to three resends at intervals of 1, 3 and 9 seconds. Reuse both `messageId` and `correlationId`. The receiver returns the saved reply without repeating the work. After the last resend, report the partner unavailable and ignore late replies. Keep event requests for later retries.

**Proposed change in [#37](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/66), pending [A10 and A11](../team11-qna-questions-note.md).** Stop waiting on the search screen after five seconds. After the initial resends, drop reads (catalogue, quote, eligibility, ratings) and ignore their late replies. Keep booking, cancellation, outcome, payout and event commands. Accept a matching late reply and retry unresolved commands every 60 seconds for up to one hour from first send, then reconcile with the other team. The proposed repeat handling for outcome and payout acknowledgements also needs confirmation. Record both answers in §8 before treating this as the joint recovery procedure.

## 5. Persistence and basic operations

Persist both Kafka data and KRaft metadata in named volumes, with the selected image's actual paths recorded. Generate and retain one cluster identity; do not reformat existing storage on restart. Save the exact image/configuration and topic definitions in version control, with secrets excluded. Record restore responsibility and a tested backup procedure; copying a live volume is not automatically a consistent backup.

The runbook must include: start/status/stop without deleting volumes; readiness check using the Kafka protocol; topic description; consumer lag and disk checks; log location; contact for an outage; and recovery with the same storage. Distinguish broker readiness from CP/PP handler readiness. Do not reset offsets, delete topics or use volume-deleting commands on shared integration data during routine troubleshooting.

On an outage, retain the request IDs and durable evidence needed for recovery. A timed-out command may already have taken effect. Only report a booking or payout as successful after receiving confirmation. Record a controlled restart and recovery test. Kafka transactions, if adopted, do not atomically commit external SQL or Stripe operations.

## 6. Verification to run after agreement and setup

All rows are **not run**. Keep dated evidence and the person/environment used; redact credentials and service-auth values. These are follow-up setup/integration checks, not additional acceptance criteria imposed on #38. Its immediate deliverable is the documented, jointly accepted host/ports/connection decision; application and restart tests follow when infrastructure and handlers exist.

| Check | Passing evidence |
| --- | --- |
| Network from both teams | CP and PP hosts **and backend containers** resolve/reach the agreed LAN client port; the controller port remains internal |
| Kafka metadata | Each actual client sees the agreed reachable address, not localhost/internal-only DNS |
| Authentication and permissions | Correct principal succeeds; wrong credential fails; CP/PP cannot produce/consume outside their agreed permissions |
| Topic inventory | Seven exact contract names, agreed partitions/replication/retention; unknown topic not auto-created |
| Broker transport round trips | The proposed temporary topic `test.cp-pp` (A15) and permitted groups `sea-cp` and `sea-pp` (A6) prove publish/consume from CP to PP and reverse; remove only this agreed test data afterward |
| Application integration, once #37/handlers exist | CP `catalogue.cities.list` request/PP reply and PP `rating.stats.get` request/CP reply with valid test IDs, envelope, authenticated clients and correlated responses; one PP event and booking/payout acknowledgements |
| Duplicate handling, once handlers exist | Record the agreement revision under test. Verify safe replay after a lost reply and check that the operation takes effect once. Label any A10 or A11 trial as provisional until both teams confirm it. |
| Controlled restart | Operator restarts with volumes retained; topic records and committed offsets remain; both clients reconnect |
| Isolation, once #39 controls exist | Fake profile rejects the integration endpoint, receives no integration credentials, and cannot authenticate there; developer runs do not consume integration replies |

Do not inject arbitrary console text into live business topics. Transport checks can precede application handlers; they do not count as completed booking/rating/event integration. Record failures honestly and leave their dependent acceptance claims open.

## 7. Rubric and delivery boundaries

This plan supports reproducible Docker deployment and cross-team API integration for the selected scope. Evidence still requires running services, both-direction exchanges, seeded features and deployment verification. A separate Kafka VM addresses only one part of the Excellent deployment description. The selected modular monolith does not meet its microservice topology requirements merely by using Kafka; gateway/discovery and wider distribution are separate team scope decisions.

#38's Done criteria additionally require actual Team 11 agreement, Tài's review, the reviewer's feedback recorded in the PR, a PR linked to the card and merged to `dev`, and the team's Review → Staging → Deployment (N/A, docs/setup only) → Done workflow. AI review does not replace that team-member review. A finished draft is not a finished card.

## 8. Agreement record — fill with actual answers

| Decision/evidence | Current value |
| --- | --- |
| Primary host/operator and backup contact | Team 11 hosts, for the demo (chat, 13 – 15 Dec); operators pending Team 11 |
| Machine or documented fallback; resources/cost | Team 11's choice; pending |
| Availability through 13 January 2027 and interview | Pending |
| Demo network and advertised listener (A1, A3) | LAN confirmed 16 Dec. Team 11 to supply the advertised address and permit the agreed client port |
| Client port / private controller port | Proposed 9092 / 9093; pending |
| Kafka image tag/digest; client versions | Pending |
| Login and permissions (A2, A6, A13) | SASL login confirmed. Mechanism, TLS, CA if applicable and ACL operator pending |
| Volume paths, cluster identity storage, backup/restore owner | Pending |
| Topic/group/retention freeze reference (#37) | [PR #66 §3–7](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/blob/53c2a86/docs/infra/37-kafka-topics-freeze.md) proposed, joint confirmation pending |
| Recovery and duplicate handling (A10, A11) | K3 dated 11 Dec is the recorded baseline. Extended retries, late command replies and acknowledgement changes await confirmation |
| CP representative + dated agreement link | Pending |
| Team 11 representative + dated agreement link | Chat, 13–15 Dec and LAN confirmation on 16 Dec. Named contact pending |
| Transport test evidence / later application test evidence | Not run; date to agree (question A4), proposed by 31 Dec, separate from the 21 Dec answer request |
| Tài review + PR/merge reference | Pending |

Tài asks Team 11 to confirm these points in the squad chat (tracked in `docs/team11-qna-questions-note.md` and `docs/team-notes.md`); record their answers here.
