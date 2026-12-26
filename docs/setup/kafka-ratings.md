# Rating requests from the Provider Portal (#126)

## Before enabling

This is a stacked integration draft. Use the Review setup from #125, the partner link from #117 and the shared core inbox migration V202612251200 from #150. With the reviews profile and cp.kafka.enabled=true, startup checks the inbox before consuming. The listener stays off in the normal stub stack. Never create a second inbox migration. RatingListenerTest applies the same shared migration to disposable PostgreSQL. It verifies that a PP retry gets the exact stored reply across repository instances, a changed correlation is rejected and a Stripe event with the same ID remains independent.

Use the local broker first. Create cp.requests and cp.responses from the partner side with one partition each, and enable the reviews overlay and local Kafka settings. Keep broker credentials outside Git. The consumer accepts envelopes from sea:pp addressed to sea:cp. Broker authentication and topic permissions are required for a shared run.

## Manual checks

1. Follow External §6 using rating.stats.get on cp.requests. Key a single provider by providerId. A batch uses correlationId under the pending F3 proposal. A batch contains one to 50 distinct UUIDs in providerIds with scope ["OVERALL"]. All replies on cp.responses use correlationId.
2. Check the order of providers, an unrated provider (null average and zero count), two shards, and no comments in the batch. A failed shard must return REVIEW_READ_UNAVAILABLE for the whole batch. The ranking query groups by shard and reads each group in its own transaction. It has no cross-shard snapshot or guaranteed five-second latency.
3. Change a review after receiving a reply and resend with unchanged ids, key and data. Compare the full wire reply. Send fresh ids for a current reading, including after an unavailable reply. Changed data for a saved id returns INVALID_REQUEST.
4. K3 saves the reply as text inside inbox_message before sending. Two consumers can calculate in parallel, but the primary key selects a single committed reply. A failed publish relies on PP resending. If the core inbox itself is unavailable, the listener fails and PP can time out. No successful reply can be sent without a durable record. Do not log request bodies or comment text. No automated purge runs in this draft. Agree a retention policy before deployment.
5. Repeat through fake PP #119 and Docker, then with Team 11 on #139. Capture redacted topic, key, correlation, counts, elapsed times and replay evidence on #126. This document records a procedure only.
