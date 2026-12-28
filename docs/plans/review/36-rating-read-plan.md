# Rating read interfaces and DTOs — #36

Status: **backend accepted by Tài**, 13 December 2026 (proposed 11 December). Decided: a customer may review again after deleting a review (the Booking lookup counts active reviews only); comment paging uses `commentsCursor` + `commentsLimit` (1–20, default 20), agreed with Team 11 in chat on 13 December, to be written into the External contract and CP–PP agreement in the contract-sync PR; routing follows `review_shard` as in the data dictionary. Waiting for Nhat Anh's frontend review. Assignee: Minh. Reviewers: Tai (Booking lookup and PP integration) and Nhat Anh (frontend response fit, #46). [Card #36](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/36) requires agreed interfaces/DTOs and matching REST/Kafka contracts, not a completed statistics engine.

> **Built (28 Dec 2026):** the read interfaces are on `dev` (#125, PR #99) and Team 11's rating requests are answered over Kafka (#126). The rules are agreed with Team 11. Different from this plan: there is no REST between the portals; `RatingReadApi` also has `getOverallRatings` for up to 50 providers at once; the error codes are those of `ReviewReadErrorCode` in the code; a repeated `messageId` gets the first reply, which is kept in `inbox_message` ([kafka-ratings.md](../../setup/kafka-ratings.md)).

This plan supplies concrete type signatures and semantic rules, written before the backend skeleton was merged.

## 1. Preserve the selected M1 architecture

- Spring Boot modular monolith; Review owns core `review_locator` and its review-shard tables. Presentation calls service interfaces; other modules never call Review repositories or query its shards.
- CP owns and calculates ratings; PP displays them. FE requests `GET /providers/{providerId}/rating-stats`; PP requests `rating.stats.get` through `cp.requests` and receives `cp.responses`.
- Routing uses lower-case hyphenated provider UUID, SHA-256 modulo 128, and a versioned bucket map to shard 0/1. No unrelated-shard scan. Proposed exact byte rule: UTF-8 UUID string, unsigned big-endian digest interpreted as an integer, then modulo 128. Pin test vectors before implementation; do not use Java `hashCode()` or signed-byte arithmetic. Full route, as in the data dictionary §10: `provider_id` → bucket → `review_bucket_map` → `shard_no` → `review_shard` (host, port, database_name, status) → one connection pool per shard; shard passwords come from `.env`, never from a table.
- Aggregate active reviews only. Overall is independently entered, not the mean of Service/Friendliness/Room. Archived reviews are excluded. No real-time rating-change push is required by CP-RATING-U01/U02.
- Auth Redis is not the rating cache. Cache Redis uses `rating:{provider_id}:{statistics_version}` with 60-second TTL.

## 2. External Java API proposal

Place the port and its immutable cross-module DTOs under `review.api` (the external DTOs live in `api/` itself, per the 15 Dec package rule; full prefix `com.roomscanner.cp.review.api`). Keep persistence/query/cache implementation and internal DTOs private to Review. Transport request DTOs and Kafka envelopes are separate from these types.

```java
public interface RatingReadApi {
    RatingStatsDto getRatingStats(RatingStatsQuery query);
}

public record RatingStatsQuery(
    UUID providerId, Set<RatingScope> scope, String commentsCursor,
    Integer commentsLimit) {}
public enum RatingScope { OVERALL, SERVICE, FRIENDLINESS, ROOM }

public record RatingStatsDto(
    UUID providerId, RatingSummaryDto overall,
    SubcategoriesDto subcategories, long totalReviews,
    List<RatingCommentDto> comments, String commentsCursor) {}
public record RatingSummaryDto(BigDecimal average, long count) {}
public record SubcategoriesDto(
    SubcategoryStatsDto service, SubcategoryStatsDto friendliness,
    SubcategoryStatsDto room) {}
public record SubcategoryStatsDto(
    BigDecimal average, long count, List<FeedbackStatsDto> feedback) {}
public record FeedbackStatsDto(
    String optionCode, String label, long count, BigDecimal percent) {}
public record RatingCommentDto(
    UUID reviewId, int overallStars, String comment, Instant createdAt) {}
```

These are signatures, not files ready for the build: each public type needs its own Java file, appropriate imports and constructor validation/defensive collection copies. No JPA annotations or Spring HTTP/Kafka types in the external port. `long` counts serialize as JSON integers; reject unsupported size bounds rather than silently overflowing a frontend integer. `BigDecimal` serializes as JSON numbers, not formatted strings. Times are ISO-8601 UTC. Do not expose shard IDs, account/customer IDs, booking references, eligibility snapshots or internal version fields in this public statistics response.

Both read ports may throw a transport-neutral `ReviewReadException` declared in the public API package:

```java
public enum ReviewReadErrorCode {
    INVALID_REQUEST, INVALID_PROVIDER_ID, INVALID_SCOPE, INVALID_CURSOR, INVALID_COMMENTS_LIMIT,
    INVALID_BOOKING_REVIEW_QUERY, COMMENTS_CHANGED, REVIEW_READ_UNAVAILABLE
}
public final class ReviewReadException extends RuntimeException {
    public ReviewReadException(ReviewReadErrorCode code, String safeMessage) {
        super(safeMessage);
        this.code = java.util.Objects.requireNonNull(code);
    }
    private final ReviewReadErrorCode code;
    public ReviewReadErrorCode code() { return code; }
}
```

Implementation logs underlying database/cache errors privately and translates them at the service boundary; do not expose SQLException, HTTP status or Kafka exceptions through the port. Adapters map these codes to their transport; Booking must propagate failed lookups as unavailable/integrity errors, not null review IDs. This exception definition is a proposal alongside the success DTOs, not a catch-all that hides programming errors.

### Request normalization and scope

- Missing scope means all four values. Adapters normalize omission to an immutable set of all four before constructing RatingStatsQuery; null scope is not valid at the Java port. Proposed explicit empty list, empty CSV element or unknown value => `INVALID_SCOPE`; duplicate valid values are deduplicated. REST CSV and Kafka array normalize identically.
- `providerId` must be a UUID; accept parsing then canonicalize before routing/cache access. Never let caller select a shard.
- Always include `providerId`, `subcategories` and `totalReviews`. A category not requested is JSON null; keep `subcategories` as an object with service/friendliness/room keys. OVERALL omitted means `overall`, `comments` and `commentsCursor` are null. OVERALL included means comments is an array, empty if none. This concretizes the contract's “parts not asked for come back as null.” Configure this DTO's serializer explicitly so a global NON_NULL setting cannot omit these keys; test REST and Kafka serialized output, not just Java field values.
- Proposed `commentsCursor` without OVERALL => `INVALID_CURSOR`. Page size: optional `commentsLimit`, 1–20, default 20 when missing; any other value => `INVALID_COMMENTS_LIMIT` (agreed with Team 11, 13 December). `commentsLimit` without OVERALL is ignored.
- No automatic filtering by caller's own reviews. Aggregates and comments are provider-wide public review data after caller authorization.

### Empty and unknown providers

Proposed selected category with zero ratings => `{average:null,count:0}`; six feedback entries with count/percent zero; `totalReviews=0`, `comments=[]`, cursor null. This distinguishes “no ratings” from a zero-star rating. The current schema labels average as number, so nullable average must be agreed with Tai/Nhat Anh/PP.

CP's rating shard is not a provider catalogue. Missing `provider_review_state` means no CP ratings, not proof that PP's provider exists or does not exist. Proposed behavior for any syntactically valid provider UUID with no data is the empty result; do not synchronously call PP or manufacture a local provider-existence check. If PP wants 404 for unknown provider, agree a separate catalogue-validation source first.

## 3. Calculation rules and numerical fixture

Use exact count/sum aggregation and decimal division; proposed rounding is HALF_UP to one decimal for averages and percentages, matching the examples. Keep full precision until final division. This rounding is a proposal, not a stated SRS rule.

For each active review: one Overall value and exactly three category scores. `totalReviews` and Overall count include every active review, even no comment/no feedback. Each category denominator counts reviews with that category score, not selected options or only the matching star group. For feedback code C:

`percent(C) = distinct reviews selecting C / category score count * 100`

Return all six seeded codes/labels for each selected category in LOW_1, LOW_2, MID_1, MID_2, HIGH_1, HIGH_2 order, including zero counts. No Overall feedback. Percentages can sum above 100 because each review may choose two options. Do not join all score/feedback rows and then sum duplicated Overall values; aggregate each grain separately before combining. PostgreSQL count and average have different empty-set behavior; map it deliberately [E2].

Deterministic fixture for SERVICE/OVERALL:

| Active review | Overall | Service | Selected Service codes | Comment |
|---|---|---|---|---|
| A | 5 | 4 | HIGH_1 | Nice stay |
| B | 1 | 5 | HIGH_1, HIGH_2 | empty |
| C | 3 | 3 | none | Helpful staff |

Expected: `totalReviews=3`, Overall average=3.0/count=3; Service average=4.0/count=3; HIGH_1 count=2/66.7%; HIGH_2 count=1/33.3%; other four codes zero. B still counts in the denominator but not comments. After archiving C, Overall=3.0/count=2; Service=4.5/count=2; HIGH_1=100.0%, HIGH_2=50.0%, sum=150.0%. Include independent Friendliness/Room scores in implementation fixtures and prove Overall is unchanged by edits to those scores.

Malformed legacy data missing a required category is an integrity problem (`REVIEW_DATA_INTEGRITY`) to flag/repair, not an excuse to invent a score or silently use an unrelated denominator. Seed the same 18 codes on both shards. Catalogue codes/labels are immutable during ordinary operation; a reviewed seed correction updates both shards and invalidates affected rating cache entries before serving the changed catalogue. Do not serve mismatched catalogue versions from old cached aggregates.

## 4. Snapshot-safe read/cache algorithm

Proposed cache value stores **all category aggregates and feedback**, not a scope-filtered response or arbitrary comments page. Scope projection happens afterward. Read comments separately on the same shard snapshot. This preserves the existing versioned key without collisions between scope/cursor variants.

1. Authenticate at the entry point and normalize input; resolve the relevant shard from the pinned bucket map.
2. Begin a bounded read-only REPEATABLE READ transaction on that shard; read `provider_review_state.statistics_version` first. For no row, use an internal version-0 empty aggregate; writers must create the state row and increment to at least 1 on the first active review transaction. Retain state rows after final review deletion so versions never reset.
3. Check Cache Redis under that exact provider/version key with a short timeout. Validate cached schema/provider/version and complete category set. On miss/corruption/unavailability calculate aggregates on the same transaction snapshot. Never read cache first using a remembered version.
4. Read the requested comments page on that snapshot; then apply scope and serialize after leaving the transaction. Cache fills carry the snapshot's version and a 60-second TTL. Writing an older version after a concurrent writer commits is harmless: subsequent requests read the newer version first.
5. Redis failure falls back to the relevant shard with bounded DB concurrency/timeouts; shard failure returns unavailability, not a stale cache response or fake zero ratings. Cache is an optimization, not a routing/existence source.

Every create/edit/archive writer locks its provider state and changes data plus increments statistics_version in one shard transaction. Comment-only edits must increment too. All aggregate queries and version read must share the same transaction/connection; separate READ COMMITTED statements could mix versions [E1]. A response may reflect the snapshot established just before a concurrent commit, but a new request after that commit reads the new version. Do not claim linearizable “latest” data at response arrival.

The bucket map is static during this milestone's normal operation. Rebalancing is a coordinated migration: stop affected writes, move the complete provider data/version, switch all readers/writers together and clear conflicting caches; this card does not implement online resharding. Keep bounded stampede protection per provider/version optional without changing semantics.

## 5. Comments pagination

Select active reviews with non-null/nonblank comments, ordered by `(created_at DESC, review_id DESC)` on the routed shard. Proposed index refinement: `(provider_id, created_at DESC, review_id DESC)`; compare the full tuple for keyset pagination and fetch `commentsLimit + 1` to determine whether another page exists. Comment edits keep original createdAt; archived comments disappear.

Proposed opaque, authenticated cursor contains format version, provider UUID, statistics_version and last tuple, with a 15-minute expiry. Bind it to the provider and OVERALL inclusion; cap encoded length and reject tampering. Use an environment-specific HMAC key, never the auth JWE key. Do not expose raw SQL or accept caller-supplied order clauses.

When statistics_version differs from cursor generation, return proposed `409 COMMENTS_CHANGED` and let the caller restart from page one. This avoids pretending pages represent one immutable snapshot across review edits/deletions without retaining historical snapshots. Busy providers may require repeated restarts; document the UX cost. Without a cursor, return the first page of the current snapshot. `commentsCursor=null` means no next page for that version.

The REST contract already mentions commentsCursor; the Kafka example currently omits it. Optional `data.commentsCursor` and `data.commentsLimit` on `rating.stats.get` provide parity; agreed with Team 11 in chat on 13 December, together with the `COMMENTS_CHANGED` restart. Record both in the External contract and the CP–PP agreement. Examples `c_20` are placeholders, not an implementation algorithm.

## 6. Booking's separate review lookup

Do not make Booking fetch public aggregates or scan locators to infer whether its customer has reviewed a booking. Proposed Review external port:

```java
public interface BookingReviewReadApi {
    List<BookingReviewLookupDto> findActiveReviews(BookingReviewQuery query);
}
public record BookingReviewQuery(UUID customerId, List<BookingReviewKey> bookings) {}
public record BookingReviewKey(UUID providerId, String bookingRef) {}
public record BookingReviewLookupDto(
    UUID providerId, String bookingRef, UUID reviewId) {}
```

`reviewId=null` means no active review in a successful lookup, never “shard unavailable.” Booking excludes orders whose bookingRef is still null (PP has not supplied a booking reference) and assigns no active review for those rows without calling Review; this does not imply permission to create a review. For submitted pairs require non-null provider UUID and nonblank opaque bookingRef of at most 64 characters; preserve bookingRef exactly, without trimming/case conversion. Require non-null customerId and list, reject null entries/duplicate pairs/over-100 batches as INVALID_BOOKING_REVIEW_QUERY, and return an empty list for an empty batch. Preserve input order and return exactly one result per pair.

Booking deduplicates keys and chunks larger owned-booking lists into batches of at most 100, maps results back to its original rows, and fails the dependent response if any required chunk fails rather than labelling failed rows “not reviewed.” Batches do not form a global snapshot. Booking derives customerId and booking/provider pairs from its authenticated, owned bookings; the port is internal-only and not a public endpoint. Review additionally filters by customerId. An untrusted frontend cannot submit a foreign customer's ID through this port.

Group by computed shard and query only the relevant shards/provider/booking/customer predicates. The active shard `review` row is authoritative. Core `review_locator` is asynchronously updated via `review_outbox` and cannot be the sole source for an immediate “already reviewed?” check; use locators for their intended my-reviews discovery, not negative proof here. No cross-module repository access or cross-database SQL join.

Proposed failure policy: any required shard failure fails the batch as REVIEW_READ_UNAVAILABLE; never return null for the failed subset. Separate shard reads are not one global snapshot. The check is advisory UI/grouping data: the write path still enforces unique `(provider_id, booking_ref)` and PP eligibility. This lookup does not authorize creation or replace `booking.eligibility.get`.

Deletion means no active review, but whether Booking's Past/Not Reviewed grouping should remember an archived review is not fully specified by the current `reviewId` wording. Decided by Tài, 13 December: active-only. After deleting a review the customer may review the same booking again, so the unique `(provider_id, booking_ref)` rule applies to active reviews only (a partial unique index on the shard). If historical participation is needed later, add a separate explicit field/type rather than treating an archived ID as editable.

## 7. REST/Kafka adapter and replay boundary

Customer REST calls use CP JWE (not Premium-only). Kafka uses the PP-issued SASL/SCRAM credentials over TLS agreed on 11 December, with topic permissions and validation of expected operation/source/target/schemaVersion. Authentication adapters call the same RatingReadApi, returning identical business data. Never copy caller-selected shard IDs into a query.

Kafka request data: `{providerId, scope?, commentsCursor?, commentsLimit?}`; scope is an array; commentsCursor and commentsLimit are the additions agreed with Team 11 on 13 December. Reply on `cp.responses`, operation `rating.stats.get`, same request correlationId, `source=sea:cp`, `target=sea:pp`, schemaVersion 1.0, response messageId and UTC sentAt. Success sets `ok=true`, `data=RatingStatsDto`, `error=null`; failure sets `ok=false`, `data=null`, existing Error shape in error. Do not emit the shortened example as a partial production DTO; absent requested values are explicit nulls under the rules above.

K3 says a repeated request messageId gets the same reply. Recomputing statistics on a duplicate can violate that after edits. **Integration handoff to #37/#39:** receiver replay persistence must retain the serialized terminal response and request payload hash for the agreed retention period, reject changed payload under the same ID, and durably enqueue/replay it before acknowledging completion. `kafka_request` tracks outbound CP requests and has no reply body; it is not the receiver replay store. The current generic inbox/outbox fields do not by themselves prove durable reply retention. Tai must select and document a schema/retention mechanism before live integration; this narrow interface card does not invent one silently.

New logical requests use new IDs to obtain fresh statistics. Exact duplicate completed requests replay the original response; transient work not yet finalized may retry. Team 11 must agree which unavailable responses are terminal and how a new retry request is identified. Never replay “no ratings” for a failed read. Contract language about redundant rating service/failover also needs an explicit topology/test owner: two application replicas sharing an unavailable shard do not prove shard failover, and this interface plan implements neither.

Proposed errors to agree in #37: REST 400 INVALID_PROVIDER_ID/INVALID_SCOPE/INVALID_CURSOR/INVALID_COMMENTS_LIMIT, 409 COMMENTS_CHANGED, 500 REVIEW_DATA_INTEGRITY, 503 REVIEW_READ_UNAVAILABLE; Kafka maps the same code/message/details without inventing an HTTP status field. INVALID_BOOKING_REVIEW_QUERY is for the internal Booking port; an invalid internally constructed query is a caller defect, not a successful absence result. Authentication errors remain at ingress. Avoid exposing database/shard names in errors.

## 8. Handoff, rubric and checks

Tai: review both ports, active-versus-archived lookup semantics, snapshot/version behavior, and coordinate empty-data/nulls, rounding, Kafka cursor/errors and reply replay with Team 11. Nhat Anh: confirm all six feedback options, no-rating display, null-versus-empty distinction, safe text rendering and comments restart UX. Missing subcategory detail per individual comment belongs to a separate internal review endpoint, not an expansion of the partner DTO.

Requirement coverage: CP-RATING-M01–M03 calculations; S04 archive exclusion; U01 correlated on-demand Kafka; U02/BE-M07 relevant-shard reads; BE-M08 cache; Medium interface/DTO separation. For the supplied M2 rubric, this supports Architecture Good and the selected Backend/API features, but does not establish full UX, deployment, teamwork or presentation marks. Do not equate selected Kafka integration with Ultimo microservice architecture or claim all-level feature completeness.

Implementation evidence required:

| Case | Expected result |
|---|---|
| Deterministic arithmetic fixture | Counts/means/percentages above, including empty feedback selections and >100% sum. |
| Empty provider | Nullable means, zero counts, six zero codes/category, no comments; no false zero on outage. |
| Scope matrix | Missing/all/each combination, explicit nulls, invalid/empty values, no Overall presets. |
| Comments | >20, equal timestamps, blank comments, cursor tamper/provider mismatch/expiry and mutation restart. |
| Cache race | Writer between version read and aggregate query cannot poison a newer key; comment edit changes version; scoped/page reads do not contaminate shared cache. |
| Sharding | Pinned UUID digest vectors; unrelated shard receives no query; two Booking batch shards only when required. |
| Locator lag and batch inputs | Create/archive before locator update still produces correct active Booking lookup; null booking refs excluded, empty/duplicate/oversized batches handled as specified, and failure in any chunk never interpreted as absence. |
| Transport | REST and Kafka data identical; auth rejects wrong caller; full six-code payload, matching correlation, duplicate reply unchanged after review mutation. |
| Failure/load | Redis down falls back boundedly; shard down returns controlled failure; counts do not overflow; malicious cursor/query rejected. |

As written on 13 December: tests are planned, not executed. Definition of Done still requires a short linked PR, real independent teammate review and recorded resolution, merge and board progression. Existing plans #40–#42 and RentXE remain untouched.

## 9. Sources and open decisions

Source baseline: `5ad7c639cee79a1cd31650b80b3446b03ada9c12` on fetched origin/main, still docs-only at publication; routing rechecked against dev `ff51b9a` on 13 December (data dictionary §10 now has `review_shard`). Updated partner authentication to the 11 December agreement; stored-reply requirements remain applicable.

- [Internal contract §6b](../../api-contract/Team12_API_Contract_Internal.md): FE response and Booking reviewId.
- [External contract §6b/catalogue](../../api-contract/Team12_API_Contract_External.md): shared scope/fields, six codes per category, Kafka envelope.
- [CP–PP agreement K3/E10](../../api-contract/PP-Agreement/CP-PP-Agreement.md): correlation and same-reply obligations.
- [Data dictionary §10](../../diagram/m2_diagram/ERD%20docs/CP-data-dictionary.md): routing, statistics_version, active/archive and locator fields.
- [CP SRS v1.2](../../milestone%20requirement/CustomerPortalSRS_v1.2.md), [Common v1.1](../../milestone%20requirement/CommonRequirements_v1.1.md): feature/architecture requirements. M2 rubric is the user's supplied assessment text.
- [E1 — PostgreSQL isolation](https://www.postgresql.org/docs/current/transaction-iso.html): statement versus transaction snapshots.
- [E2 — PostgreSQL aggregate functions](https://www.postgresql.org/docs/current/functions-aggregate.html): numeric averages/counts and null/empty behavior. Consulted 11 December 2026; use the deployed PostgreSQL version's equivalent semantics.

Review decision list: nullable empty averages; one-decimal HALF_UP; scope/null defaults; version-bound cursor/409 and Kafka commentsCursor + commentsLimit (agreed with Team 11, 13 December); active-only Booking lookup (decided 13 December); aggregate-only cache value; digest byte convention; replay persistence/retention and redundant-service scope. These are documented proposals/gaps, not unilateral edits to the agreed API.
