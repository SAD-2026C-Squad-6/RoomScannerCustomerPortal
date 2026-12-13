# Contract synchronization — review gates (13 December 2026)

Part of #40; related #36, #41, #42, #34 and #58. Author: Minh, with AI-assisted preparation and an independent design review. This is a **draft PR**, not an instruction to treat every backend decision as a fully approved frontend contract. No implementation/runtime evidence is claimed.

## Decisions represented by this draft

| Area | Source / status | Required before merge |
|---|---|---|
| Account/Profile | #58 merged, Tai accepted masked passport and JPEG/PNG | Edward verifies mock/UI compatibility and the combined auth transition. |
| Session/CSRF | #49 revision `a8d6ff5`; Tai accepted S1–S6 and asked for revisions | Tai re-review and Edward approval of cookie transport, plain CSRF cookie/header, bootstrap and retry behavior. |
| Google SSO | #50 revision `bd632f9`; backend policy accepted | Edward verifies result/ticket UX, session coordinator and fresh-flow recovery. |
| WebSocket/inbox | #51 revision `c45040d`; publication column and transaction accepted | Nhat Anh confirms control protocol, eligibility/history and #35 port semantics; Tai checks recovery changes. |
| Rating paging | #52 revision `935166c`; Tai records Team 11 agreement on 13 Dec | Nhat Anh confirms frontend paging/empty data; Tai verifies the partner-facing wording against the squad agreement. No new partner sign-off is claimed here. |
| Premium/events | #57 revision `8d49f40`; Tai decided favourites endpoint, expiry dates and server checks | Edward/Nhat Anh verify endpoint/UI details and Tai verifies expiry semantics. |

The Internal, External and combined endpoint documents are updated together. The CP–PP E10 table gains the matching cursor/limit. Notification dictionary §8 gains `published_at`; this is a schema proposal accepted by Tai, **not an executed database migration**. Sources are the PR reviews, [team notes](../team-notes.md), accepted [Account/Profile addendum](Account-Profile-Addendum-Proposed.md), current SRS and published contract baseline `10f89a7`.

## Wire changes to coordinate

- Login/SSO/refresh: remove refresh token from JSON, use HttpOnly cookie; role in refresh JSON; CSRF bootstrap and plain cookie/header pairing. Update FE services, mocks and session/race tests together.
- Registration/activation/profile/avatar: explicit errors, 24-hour activation, user-triggered activation page, birthday/masked passport, JPEG/PNG upload bounds and signed avatar URL lifecycle.
- SSO: no automatic email linking; verified email required for new registration; errors include unavailable/conflict; both consumed-ticket collision directions require a new Google flow.
- Notifications: first-message auth, readiness/heartbeat/close codes, durable publication versus best-effort push, current entitlement and recoverable inbox. 4429 is reserved later, not an initial acceptance requirement.
- Rating: commentsCursor/commentsLimit on both REST and Kafka; COMMENTS_CHANGED restarts paging; consistent null/empty/feedback semantics.
- Premium/events: favourites list, unknown/cancelled event error, last paid dates retained after expiry; membershipTier remains authoritative.

## Explicit follow-ups and open boundaries

1. Merge dependencies/review approvals above before making this draft the team's implementation baseline. #49/#50/#51 are not merged merely because this draft refers to their proposed wire behavior. Link their merged plan files when available; the PR URLs remain the interim source.
2. Tai owns ERD draw.io updates and `premium_subscription.expiry_notified_at` from #57. This draft does not edit the drawing or add that second column on his behalf. A sent marker alone does not guarantee exactly-once email after a crash; the job/Notification interface still needs durable dedupe and retry semantics.
3. `activeTo` is date-only. Retained dates are for the expired-state display, not proof of entitlement or a browser-local expiry instant. Premium must define the authoritative calendar boundary before an exact client timer is used. Server checks remain authoritative meanwhile.
4. Kafka host credentials/contacts and per-topic ACLs await Team 11 (#38/#37); no guessed endpoint, secret or external acceptance is added.
5. Google Cloud project, owner identity and deployment origin need actual setup inputs; no project or IAM grant has been made. Fake dev identity #29 still depends on the unmerged #26 backend skeleton.
6. Activation resend/recovery remains a separately agreed flow. This draft preserves the existing activation GET with explicit-click UX, not a claim that GET mutations are ideal.
7. After acceptance, synchronize the official squad copy in SharedDocumentation in its own branch/PR. Do not push a pending cross-team contract directly into its main branch.

## Validation

Check all modified Markdown links/anchors and changed JSON examples, paired Internal/full endpoint sections, no refresh credential in browser JSON, no full passport in profile output, and consistent E10 fields/errors. Independent review findings are handled in PR discussion; AI feedback is not substituted for the named teammate approvals. No tests against a running backend or real Google/PP deployment are claimed.

Independent documentation review used GPT-6.2-astra/high. The author checked and addressed its findings: bounded auth replay and logout cleanup; pre-consumption SSO validation; complete socket payload and publication semantics; favourite removal after Premium expiry; E10 empty/error semantics separated from confirmed pagination; channel-specific delivery and subscription deduplication wording. The author's final edits are not a second independent approval.

Local checks passed: 26 changed JSON examples parsed, five new relative file links resolved, 13 updated Internal/combined sections matched, the External/combined rating section matched, and wire-format invariants plus `git diff --check` passed. These checks do not establish executable endpoint behavior.

Board flow: Review → Staging → Deployment → Done; this documentation-only change records deployment N/A, while implementation cards require execution evidence.
