# Independent content review — #36

11 December 2026. One user-authorized native agent reviewed the rating-read plan read-only against the current rating contracts, SRS and data dictionary. It found no blocking arithmetic/versioned-cache defect, and raised two interface gaps plus three refinements. Primary author applied the changes; this is not a second independent approval or runtime test.

| Finding | Resolution |
|---|---|
| Booking batch lacks null/blank references, limits and chunk behavior | Exclude orders without bookingRef; validate opaque nonblank refs <=64 characters without alteration; empty batch returns empty; reject duplicate/over-100 input; caller chunks and cannot turn failed chunks into absence. |
| Ports define success but no failure type | Added transport-neutral ReviewReadException/ReviewReadErrorCode; wire adapters map codes, Booking propagates failures and repositories stay private. |
| Cache label/catalogue corrections can stay stale | Catalogue immutable normally; reviewed corrections coordinate seeds on both shards and cache invalidation. |
| Global NON_NULL serialization could violate scope contract | Explicit serialized null keys required and covered in REST/Kafka checks. |
| Missing scope representation ambiguous | Adapters expand omitted scope to all; null/empty invalid at service boundary. |

Primary checks: relative source links exist, UTF-8/whitespace checked, arithmetic fixture recomputed with decimal HALF_UP. No Java build, database/cache/Kafka test or integration execution took place. Signatures remain proposed source snippets for the later skeleton, not compiled implementation.

Open choices remain explicit in the plan: empty averages, rounding, cursor mutation/restart semantics and partner cursor support, archived-review grouping, reply-replay storage/retention and redundancy. Tai/Nhat Anh and, for wire changes, Team 11 must review; AI critique does not meet the teammate-approval requirement by itself.
