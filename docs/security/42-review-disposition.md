# Independent review disposition — #42

11 December 2026. One user-authorized native agent performed a read-only independent content review of the WebSocket plan against the RoomScanner contract, dictionary and #40 draft. The primary author applied and checked the fixes below. No second agent approval, runtime test, team approval or lecturer approval is claimed.

| Finding | Resolution in `42-websocket-plan.md` |
|---|---|
| High: suppressed/unpublished EVENT work could appear as historical inbox content | Proposed nullable `notification.published_at`; explicit publication transaction and visibility predicate. Unpublished suppressed rows stay hidden; historical access and new delivery have distinct rules. This is a proposed migration requiring team review. |
| High: terminal outbox/claim semantics absent from current schema | Primary self-review had concurrently added a single-worker algorithm using existing attempt_count/available_at/delivered_at/last_error fields. Final draft explicitly excludes attempts >=5, distinguishes notification statuses from outbox fields, and removes claim/lease assumptions. |
| Medium: partial delivery across tabs has no aggregate result | Added result precedence for accepted, no-valid-socket, suppressed and dependency-failure cases; socket rejection cannot suppress a customer notice. |
| Medium: authenticated control-frame flood unbounded | Added pong matching, frame/byte budgets and bounded fragmented-message assembly. |
| Medium: REST merge leaves EVENT data visible after Premium expiry | Added expiry-boundary hiding, authoritative subscription/page refresh, purge of EVENT view models and server-filtered counts. |
| Optional: unspecified subprotocol | Explicitly no selected subprotocol initially. |
| Optional: duplicate auth messages race | Added AUTHENTICATING state entered atomically before validation. |
| Optional: repeated 4401 could loop refresh | One refresh budget across consecutive failed connections; reset only after stable authentication or explicit new login. |

Local validation: source-file links, UTF-8, required acceptance topics and whitespace checked. Example notification JSON parsed. Planned load, authorization, concurrency, recovery and end-to-end tests are not executed because this task creates documentation only.

Remaining decisions for Tai/Nhat Anh: publication field/migration and history policy, transactional eligibility locking across modules, port/result semantics, control messages/limits and single-process topology. #40 transport assumptions remain proposals. External guidance and AI critique do not replace the team's independent reviewer requirement.
