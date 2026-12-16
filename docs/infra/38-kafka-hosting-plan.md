# #38 — Shared Kafka hosting proposal

**Update 16 December 2026 (from Team 11 in chat):** there is no shared broker during development. Each team runs its own
Kafka in Docker (CP: the local broker of `39-fake-pp-responder-plan.md`); CP connects to Team 11's broker **only at the
demo**, with a username and password. A connection test before the demo is agreed, with no date yet. The broker date (18
December) and the connection test on 21 December no longer apply. **The connection is over the local network (LAN):** both teams'
machines are on the same network, so the public address, firewall allow-list and public certificate below are not
needed. Open: Kafka version, login method and TLS (A2), topics (A5) and the test date (A4), in
`docs/team11-qna-questions-note.md`.

Status: **CP side decided by Tài, 13 December 2026: Team 11 (PP) hosts the broker; both teams reach it on a public address over TLS with SASL/SCRAM and a firewall allow-list (no VPN). Waiting for Team 11 to confirm and fill section 8.** Prepared for Minh on 11 December 2026 with AI assistance. Reviewer: Ngọc Tài. Target: 12 December; Sprint 2 ends 14 December under the 10 December re-plan.

This is the infra note for [card #38](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/38). It proposes a concrete setup without claiming that a machine has been provisioned or that Team 11 has accepted it. Record their response in section 8 before treating the hosting decision as agreed.

## 1. Existing decisions and scope

- CP remains a Spring Boot modular monolith, with Medium frontend/backend and the selected Kafka integration. Sharing Kafka does not change the backend to microservices.
- Card #38 requires **one agreed shared integration broker**; the actual host is still pending. Developers may use a separate local broker with the fake PP responder; that is not evidence of integration with Team 11.
- The existing agreement K1–K3 and typed contract define seven topics, envelope fields, service authentication and retries. Preserve these; #37 owns the joint contract freeze.
- Tai's inspected `origin/chore/28-docker-compose` explicitly leaves Kafka out pending #38. Add a shared-broker configuration to the consuming applications after agreement; do not accidentally start two independent brokers for squad integration.

Source baseline: CP `origin/main` `5ad7c639cee79a1cd31650b80b3446b03ada9c12`; inspected Docker branch `759e92251417182e2787b41058535b54426f1726`; [sprint plan](../meeting-minutes/sprint%20planning%20%232%20%2805-12%29.md), [agreement](../api-contract/PP-Agreement/CP-PP-Agreement.md), [typed external contract](../api-contract/Team12_API_Contract_External.md). This note does not modify these sources.

## 2. Recommended hosting arrangement

**Decision (CP side, 13 December): one Dockerized Apache Kafka broker in KRaft combined broker/controller mode, run by Team 11 (PP).** PP already creates CP's SASL/SCRAM username and password (agreement G7), and that happens on the broker, so PP hosting keeps users, ACLs and topics in one place. Both backends connect to one stable public DNS name or IP over TLS; the host's firewall allows only the two teams' addresses, and the controller port is never exposed. No VPN. Team 11 names a primary and backup operator through submission and the interview, and confirms machine, availability and any cost; this task provisions nothing.

Combined mode keeps a small development deployment manageable. It is not a high-availability cluster. A single broker/controller or its disk going down interrupts both teams. Persistent storage helps a normal restart; it does not protect against loss of that machine. Apache documents this development trade-off in its [KRaft guidance](https://kafka.apache.org/41/operations/kraft/).

If Team 11 cannot host, fall back to one nominated machine with Docker and a stable private address, agreed working hours and sleep disabled during integration sessions. Record this as the selected fallback, including its availability limitation. Do not describe a second container on the same machine as a separate VM.

| Responsibility | Proposed assignment, pending acceptance |
| --- | --- |
| Decide host and primary/backup operators | Team 11 hosts (Tài, 13 Dec); Team 11 names the operators |
| Configure broker, storage, network and access | Team 11 operator |
| Verify CP host and backend-container connectivity | Minh |
| Verify PP host and backend-container connectivity | Named Team 11 representative |
| Freeze topic provisioning/envelopes with Team 11 | Tài, #37; Minh reviews |
| Record agreed endpoint and runbook in both repos | Each team's integration owner |

Use the official JVM `apache/kafka` image. At implementation, choose one supported version compatible with both teams' clients, pin its exact tag/digest and record it in section 8. The [Apache Docker guide](https://kafka.apache.org/41/getting-started/docker/) is the image reference; its versioned examples are not a mandate to upgrade either team's dependencies. Do not use a floating `latest` tag in the submitted deployment.

## 3. Network and client configuration

Proposed private client port: **TCP 9092**. Proposed controller port: **TCP 9093**, internal to the broker container/network only. Publish only the client port, and allow only the two teams' backend addresses in the host firewall. Do not publish the controller port or route it through an HTTP gateway.

| Caller | Bootstrap and advertised address |
| --- | --- |
| CP backend on a developer host | `<pp-broker-address>:9092` |
| CP backend inside Docker | Same address, resolvable/reachable inside that container |
| PP backend on a host or inside Docker | Same address, tested from both contexts |
| Browser/frontend | No direct Kafka connection; it calls its own backend |

`listeners` is where Kafka binds; `advertised.listeners` is the address it returns in metadata. Bootstrap success alone does not prove the returned address works. The advertised client address must not be `localhost`, `0.0.0.0` or a Docker service name that the other team's machine cannot resolve. For the simplest shared setup, both teams use the same public DNS endpoint. If an extra internal listener is later needed, document and test its distinct port/address separately. See [Apache listener configuration](https://kafka.apache.org/41/configuration/broker-configs/#advertised.listeners).

Proposed settings, **not a complete executable broker file**:

```properties
process.roles=broker,controller
listeners=CLIENT://0.0.0.0:9092,CONTROLLER://0.0.0.0:9093
advertised.listeners=CLIENT://<pp-broker-address>:9092
listener.security.protocol.map=CLIENT:SASL_SSL,CONTROLLER:PLAINTEXT
inter.broker.listener.name=CLIENT
controller.listener.names=CONTROLLER
auto.create.topics.enable=false
```

The host operator must supply the chosen version's node/quorum/bootstrap configuration, inter-broker credentials, certificates and authorizer settings before this can run. The controller's plaintext transport is confined to the isolated single-node setup; revisit that choice if controllers are split across machines.

Proposed application configuration contract for both teams:

```text
KAFKA_BOOTSTRAP_SERVERS=<pp-broker-address>:9092
KAFKA_SECURITY_PROTOCOL=SASL_SSL
KAFKA_SASL_MECHANISM=SCRAM-SHA-256
KAFKA_CLIENT_ID=<cp-or-pp>-<environment>-<instance>
```

These names are a proposed application mapping, not automatically recognised Spring Boot variables. The backend configuration must explicitly map them to its Kafka client settings. Supply per-team credentials and CA trust through private runtime configuration, never committed examples. Check certificate hostname validation against the agreed DNS name. Test routing from the actual backend container; a successful check on the laptop alone is insufficient.

The 11 December agreement now specifies PP-issued CP credentials using SASL/SCRAM over TLS. Use separate CP/PP broker principals and topic/group permissions. `X-Service-Auth` remains for REST fallback; it is no longer specified as a mandatory Kafka record header. Do not send end-user access tokens to Kafka as a substitute. The agreement's shorthand about own request/reply topics needs an explicit ACL matrix in #37 covering all producer/consumer directions below, including events and acknowledgements; a literal request-write/reply-read-only ACL would block responders. Kafka supports these distinct controls through [authentication, TLS and authorization](https://kafka.apache.org/41/security/).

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

Producer `acks=all` and idempotence are proposed client defaults. They do not make a one-replica broker survive host loss or prevent repeated business work across application retries. [Apache producer settings](https://kafka.apache.org/41/configuration/producer-configs/) explain these producer guarantees. K3's same-ID resend and durable same-reply handling remain application work. CP's `kafka_request` has no stored reply body and does not itself implement receiver replay. The 11 December K3 supersedes the earlier generic retry text: wait 5 seconds, up to three resends, waiting 1, 3 and 9 seconds between tries, then report unavailable and ignore late replies; event requests remain for later retries. On-screen search/room-list waiting stops after the first 5 seconds. #37 must define safe recovery for ambiguous booking/payment outcomes without treating a timeout as proof of failure.

## 5. Persistence and basic operations

Persist both Kafka data and KRaft metadata in named volumes, with the selected image's actual paths recorded. Generate and retain one cluster identity; do not reformat existing storage on restart. Save the exact image/configuration and topic definitions in version control, with secrets excluded. Record restore responsibility and a tested backup procedure; copying a live volume is not automatically a consistent backup.

The runbook must include: start/status/stop without deleting volumes; readiness check using the Kafka protocol; topic description; consumer lag and disk checks; log location; contact for an outage; and recovery with the same storage. Distinguish broker readiness from CP/PP handler readiness. Do not reset offsets, delete topics or use volume-deleting commands on shared integration data during routine troubleshooting.

On an outage, applications follow updated K3 and retain durable business recovery evidence; a timeout is not proof that an operation had no effect; they must not claim a booking or payout succeeded because a message was queued. Record a controlled restart and recovery test. Kafka transactions, if adopted, do not atomically commit external SQL or Stripe operations.

## 6. Verification to run after agreement and setup

All rows are **not run**. Keep dated evidence and the person/environment used; redact credentials and service-auth values. These are follow-up setup/integration checks, not additional acceptance criteria imposed on #38. Its immediate deliverable is the documented, jointly accepted host/ports/connection decision; application and restart tests follow when infrastructure and handlers exist.

| Check | Passing evidence |
| --- | --- |
| Network from both teams | CP and PP hosts **and backend containers** resolve/reach the broker address on 9092; other addresses are refused by the firewall; remote controller port is inaccessible |
| Kafka metadata | Each actual client sees the agreed reachable address, not localhost/internal-only DNS |
| Authentication and permissions | Correct principal succeeds; wrong credential fails; CP/PP cannot produce/consume outside their agreed permissions |
| Topic inventory | Seven exact contract names, agreed partitions/replication/retention; unknown topic not auto-created |
| Broker transport round trips | Operator-provisioned temporary diagnostic topic(s), approved ACLs and disposable groups prove publish/consume from CP to PP and reverse; remove only this agreed test data afterward |
| Application integration, once #37/handlers exist | CP `catalogue.cities.list` request/PP reply and PP `rating.stats.get` request/CP reply with valid test IDs, envelope, authenticated clients and correlated responses; one PP event and booking/payout acknowledgements |
| Duplicate handling, once handlers exist | Same message IDs replay safely, reply loss recovers according to agreed K3, no duplicate business side effect |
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
| Public DNS/IP, firewall allow-list (no VPN) | Not needed: the connection is over LAN (16 Dec). Their broker must advertise its LAN address as an external listener, and their machine must allow port 9092 |
| Client port / private controller port | Proposed 9092 / 9093; pending |
| Kafka image tag/digest; client versions | Pending |
| TLS/CA, SCRAM principals and ACL provisioning owner | Team 11 says username and password; mechanism and TLS open (question A2); no secrets here |
| Volume paths, cluster identity storage, backup/restore owner | Pending |
| Topic/group/retention freeze reference (#37) | Pending |
| CP representative + dated agreement link | Pending |
| Team 11 representative + dated agreement link | Chat, 13 – 15 Dec: own broker per team in development, connect to theirs at the demo |
| Transport test evidence / later application test evidence | Not run; date to agree (question A4), proposed by 31 Dec |
| Tài review + PR/merge reference | Pending |

Tài asks Team 11 to confirm these points in the squad chat (tracked in `docs/team11-qna-questions-note.md` and `docs/team-notes.md`); record their answers here.
