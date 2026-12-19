# Review backend integration draft

This builds on the [rating read plan](../review/36-rating-read-plan.md). Keep the `reviews` Spring profile off for the Sprint 3 stack. The default application does not migrate the review directory or open shard connections.

## Reproduce on this branch

Run `./mvnw -Dtest=ReviewFlowTest test` from backend with JDK 25 and Docker. On Windows use `mvnw.cmd`. The test starts one PostgreSQL 17 core, two PostgreSQL 17 shards and a disposable Redis server. Both Redis clients point at that one test instance. The application uses the CACHE template for ratings. The booking key fixture, mocked SessionLookup and eligibility decisions are test-only. Do not copy the fixture to production. It occupies #75's migration slot. Remove it and populate real booking rows when integrating #75.

## Before activating on dev

1. Integrate the account stack and #75's real `booking_mirror`. Check the migration order with #30 and #78. Move the opt-in directory migration into the common core path with an agreed version when #75 is present. Leave shard migrations separate. Flyway checks each shard on first use. Do not switch profiles on an already migrated core without retaining its Flyway locations.
2. Supply the existing review DB settings and a separate random 32-byte base64 `CP_REVIEW_CURSOR_KEY`. Do not reuse account keys. The browser uses the existing customer JWE, Origin and CSRF flow. Keep `CP_REVIEW_SERVICE_AUTH` unset until a strong shared credential and protected transport are agreed. Only the partner GET rating path accepts that header, without browser credentials. Never expose the secret through frontend config.
3. In infra, merge `docker-compose.yml` and `compose.reviews.yml` with `docker compose -f docker-compose.yml -f compose.reviews.yml up --build` on a dedicated database. The overlay selects only `reviews`. Keep any other needed profiles explicit. The backend can start before the directory seed. Missing routes fail closed.
4. Provision the [#32 directory](../data/32-seed-data-plan.md) via #30. For a disposable empty core using the default Docker names, the equivalent SQL is below. The two shard migrations install the 18 feedback choices. Coordinate this with #30 to avoid double inserts. For a host JVM use the host-mapped ports and names instead.
5. Supply `BookingEligibilityApi` through PartnerClient when #37 adds `booking.eligibility.get`. Until then POST /reviews returns 502 without a trusted decision. A booking lookup alone cannot authorize creation. Route Kafka `rating.stats.get` to `RatingReadApi` after correlation and deduplication are ready. Kafka, the actual PP service, frontend pages and #30 data are unverified.

```sql
BEGIN;
INSERT INTO review_shard VALUES
 (0,'review-shard-1',5432,'cp_review','ACTIVE'),
 (1,'review-shard-2',5432,'cp_review','ACTIVE');
INSERT INTO review_bucket_map SELECT i,i/64,1 FROM generate_series(0,127) i;
COMMIT;
```

## Consistency and recovery

The bucket map is static during a run. Stop writes and coordinate a data move and restart before changing endpoints or mappings. A provider lock serializes changes. The active row, three scores, chosen options, version and pending locator event commit on the same shard. The core index can lag. Retry My Reviews if a new review is missing. Booking reads active rows on the routed shards directly. An archive frees that booking for another review. Inspect undelivered `review_outbox` rows and their attempt counts if the index lags. Fix missing core references before retrying. Older events cannot undo a later archive.

Ratings use a repeatable-read snapshot, current version first, then a 60-second Redis key. Comments stay out of Redis. Missing routes and failed reads never mean zero reviews. An encrypted and authenticated cursor uses a dedicated key to hide internal versions. Keep provider, requested scopes and page size stable. After 15 minutes, invalid continuation returns 400. A changed rating returns 409 COMMENTS_CHANGED. Start again at page one. Owner pages are ordered by review UUID and reflect the current locator, without a cross-shard snapshot.

Prepared with AI assistance. Requires teammate review and integrated tests before promotion.
