# Reviews and rating statistics (#125)

The browser calls CP with a live CUSTOMER access token and CSRF on writes. PP uses Kafka. There is no partner HTTP login for rating statistics. See [Internal §6](../api-contract/Team12_API_Contract_Internal.md), [the rating read plan](../plans/review/36-rating-read-plan.md) and [BookingPaymentApi](../plans/backend/33-payment-port.md).

## Local stack

1. In `infra/.env`, keep the two shard credentials from the Docker guide and set an independent `CP_REVIEW_CURSOR_KEY` (base64 of 32 random bytes). Generate it locally, for example with `openssl rand -base64 32`. Keep the same value across backend restarts. Keep secrets out of Git.
2. Run `docker compose -f docker-compose.yml -f compose.reviews.yml up -d --build --wait` from `infra`. The overlay activates `reviews`. For local test customers only, set `CP_REVIEW_PROFILES=dev,reviews`. Use a separate local project and free ports for this. Keep the test seed away from deployed data. For reviews together with Kafka, live notices and the test data, use [the full setup](full-stack.md).
3. The directory and locator are normal core Flyway migrations. The overlay provisions an **empty** directory once under a transaction lock. It maps buckets 0–63 to shard 0 and 64–127 to shard 1 per [#32](../plans/data/32-seed-data-plan.md). Existing routes are preserved. Each pool uses the endpoint from `review_shard` and runs its shard migrations on first connection. Check both shards for 18 feedback choices. With `CP_REVIEW_PROFILES=dev,reviews`, both shards also get the test reviews of #138: sign in as `liv.parker@example.com` and My Reviews shows two, one from each shard. Their dates count from the day core loaded its test bookings.
4. For a host JVM, leave the local directory initializer off. Use host-reachable directory records with the mapped ports. Set `REVIEW_DB_USER`, `REVIEW_DB_PASSWORD` and the cursor key. A missing route fails with `503 REVIEW_READ_UNAVAILABLE`.
5. Run `./mvnw -B clean verify` in `backend` with JDK 25 and Docker. ReviewFlowTest exercises real booking tables, two shard databases, the index, Redis and browser endpoints with a simulated PP. It also forces a transient failure updating the core index. ReviewResilienceTest checks cache failure and cursor expiry.

## Integration order

- `BookingPaymentApi.checkReviewEligibility` requests PP evidence via `PartnerClient.reviewEligibility`. The signed-in customer must match the evidence, and a confirmed mirror must match the booking, owner, provider, check-in and property time zone. Both the verified partner timestamp and CP's clock must reach that first local stay day. Denials need the complete §6c evidence and an applicable reason. A local mirror cannot grant eligibility by itself.
- The same BookingPaymentService handles Premium and review eligibility. The reviews profile adds ReviewEligibilityService. Missing partner evidence returns 502, so the in-process stub cannot authorize a review. Keep this delegate, the confirmed local mirror check and a single PartnerClient.Eligibility definition when integrating #154. Run ReviewFlowTest on both shards, then verify My Bookings before and after creation and archive with the partner adapter.
- #127 can use `BookingReviewReadApi.findActiveReviews` with the authenticated customer and up to 100 distinct booking keys. Preserve the caller's order. An actual absence has a null review ID. Propagate shard failures. The bean requires the reviews profile. #126 handles Kafka statistics separately.

## Consistency and recovery

The bucket map is static during a run. Stop writes and coordinate a data move and restart before changing endpoints or mappings. A provider lock serializes changes. The active row, three scores, chosen options, version and pending locator event commit on the same shard. The core index can lag. Retry My Reviews if a new review is missing. Booking reads active rows on the routed shards directly. An archive frees that booking for another review. Inspect pending `review_outbox` rows and their attempt counts if the index lags. Older events cannot undo a later archive.

Ratings use a repeatable-read snapshot and read the current version before consulting Cache Redis. Positive versions can be cached for 60 seconds. Comments stay out of Redis. An authenticated, encrypted cursor hides internal versions. Keep the provider, requested scopes and page size stable. A 15-minute expiry returns 400. A changed rating returns 409 COMMENTS_CHANGED. Start again at page one. My Reviews uses the original shard creation time, newest first, then descending UUID to break ties. The encrypted cursor carries both values. Edits and outbox retries cannot move an older review to page one. This is a live index, so a late entry can require a refresh. The directory migration stores this time in `review_locator.created_at`.

## Checking booking references

For a new `POST /reviews`, reject a blank `bookingRef`, an ISO control character or more than 64 Unicode code points with `400 VALIDATION_FAILED` before requesting eligibility. Pass accepted values to Booking unchanged. The internal lookup in My Bookings still matches existing opaque references exactly, so one previously stored reference cannot invalidate the whole batch just because it contains a newline.

To check the distinction, run `./mvnw -B -Dtest=ReviewFlowTest test` in `backend`. In Docker, try a newline in the JSON string (`"bookingRef":"bkg_7\n"`) with an authenticated customer and valid CSRF. Check that the response identifies `bookingRef` and that no review or outbox entry appears. See [the #125 evidence](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/125#issuecomment-8115588160) for the merged baseline and the separate local-stub run.
