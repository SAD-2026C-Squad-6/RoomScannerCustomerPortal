# Security implementation plan — issue #40

Status: **revised 14 December 2026** after [Edward’s review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/49#pullrequestreview-6319621437). Minh owns this design.

> **Built (1 Jan 2027):** login, sessions, lockout, CSRF, rate limits and the access rules are on `dev` (#81–#83, #87, #96, #159); [account-security.md](../../setup/account-security.md) describes them. Google sign-in (#128, PR #100) and the live socket (#129, PR #101) are on `dev` too, since 28 Dec. Changed since this plan: there is no REST between the portals (22 Dec), so the parts about `X-Service-Auth` are gone. The words "proposed" and "pending" below are from 14 December.

Card: [#40](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/40). Related work: #26 backend skeleton, #29 dev identity, #41 Google SSO, #42 WebSocket, #27/#44 frontend authentication.

## 1. What stays from Milestone 1

RoomScanner remains one Spring Boot modular monolith. Controllers call services; other modules receive identity through an interface/DTO, never through Account repositories or entities. Premium eligibility remains a current backend entitlement check, not a token flag.

The following are existing requirements/design, not new proposals:

| Requirement or decision | Implementation obligation |
|---|---|
| CP-LOGIN-S01 | Activated local account signs in by email or phone plus calling code; both identifiers resolve to the same account. |
| CP-LOGIN-M01 | Issue encrypted application JWE access tokens. Plain signed JWT alone does not satisfy Medium. |
| CP-LOGIN-M02 | Five failed logins within 60 seconds block the account; combine email and phone attempts. Document duration/recovery. |
| CP-LOGIN-M03/M04 | Reject expired/revoked tokens; use dedicated Auth Redis for revocation checks. |
| CP-LOGIN-U01/U02 (selected) | Google sign-in also creates a CP JWE session; local and SSO sessions support refresh. |
| Internal contract §2 | Access lifetime 900 seconds; refresh lifetime 7 days; rotate refresh tokens and revoke the session on reuse. |
| Dictionary §4, D9 | `refresh_token` is in PostgreSQL. Revocation/lockout/SSO state are in Auth Redis, separate from Cache Redis. |
| Account model | `customer.customer_id = account.account_id`; `auth_version` invalidates credentials after security changes. SSO accounts have no local password. |

**No access-token SQL table is needed.** The JWE carries short-lived claims, PostgreSQL holds account/session state, and Redis holds revocation entries. This preserves the ERD allocation rather than treating its lack of an access-token table as an omission.

Account sharding and the login circuit breaker remain outside selected scope. This plan does not add password-reset, account-linking, or new business features.

## 2. Decisions and delivery scope

| ID | Decision accepted by Tai; frontend review pending | Why / impact |
|---|---|---|
| S1 | Access token in frontend memory, sent as `Authorization: Bearer`; refresh token only in an HttpOnly cookie. | Preserves the bearer flow and restores login after reload/Stripe navigation; changes the current refresh JSON contract. |
| S2 | Each login creates a separate refresh `family_id`; absolute session lifetime is 7 days from login. | Multiple devices work independently. Rotation inherits the original expiry, avoiding unlimited sliding sessions. |
| S3 | Lock for 15 minutes from the fifth failure, without extending it on blocked attempts; automatic recovery. | Concrete, bounded recovery policy for M02; duration is a proposal, not a lecturer-specified value. |
| S4 | Check current account and live refresh-family state on each authenticated request, in addition to Redis JWE revocation. | Durable revocation survives Redis data loss; adds one indexed database read. No positive auth cache initially. |
| S5 | Same-origin browser deployment through a reverse proxy; `/api` is stripped before forwarding. | Fits the frontend proxy decision; simplifies cookies, CORS and CSRF. Backend contract routes stay `/auth/...`, not `/api/auth/...`. |
| S6 | Strict refresh reuse rejection, including ambiguous retries; no replay grace window. | Preserves contract reuse semantics; lost responses may force sign-in. Client must serialize refreshes. |

Tai's [PR #49 review](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/49) accepts S1–S6, with one browser tab in Sprint 3 and Spring's cookie CSRF repository. Edward agreed with S1/S5/S6 and requested the login, guest access, CSRF and logout rules below. Synchronize agreed changes with the accepted #58 addendum in one contract PR after the frontend review; until merged, the canonical wire contract is unchanged by this plan.

### 2.1 Sprint 3 versus later

| Delivery | Scope and acceptance |
|---|---|
| Sprint 3 required | Local login, JWE validation, SQL refresh families/rotation/reuse rejection, Auth Redis revocation and 5-failure/60-second lockout with a 15-minute lock, logout, single-tab session restoration, CSRF/origin checks, ownership/role enforcement and controlled dependency failures. Include the relevant §9 tests. |
| Sprint 3 password baseline | Use Spring's maintained Argon2id encoder with an explicitly recorded initial parameter set supported by #26; verify hash/match and resource limits on the target. Never postpone password hashing itself. Extensive tuning/benchmarking is later. |
| Sprint 3 public routes | Throttle guest browsing and apply a separate per-source limit to `POST /auth/login` before account lookup (§5). Guest provider pages show rooms and a sign-in prompt for ratings (§8). |
| Sprint 4 integration | Google SSO (#41) reuses the same session/CSRF machinery; authenticated notification WebSocket (#42) reuses token/family validation. Their plans define delivery details. |
| Later hardening | Cross-tab coordination/Web Locks, advanced IP throttling, routine automated key rotation and comprehensive Argon2 benchmarking. No multi-tab support or measured performance claim before these are implemented/tested. |

Even before automated key rotation, keep keys out of Git/logs and document a manual compromised-key replacement that forces re-login. Later hardening does not relax token validation, encrypted transport, CSRF, transaction correctness or access checks.

## 3. Backend responsibilities

Suggested classes are implementation names, not new architecture containers:

- `account.controller`: validate transport DTOs, delegate, write cookies; no repository calls.
- `account.service.AuthService`: local authentication, token issuance, activation integration and refresh/logout orchestration. `SessionService` may be an internal collaborator.
- `account.repository`: account and refresh-token persistence. Transactions are owned by the service.
- `shared.security`: request authentication, JWE codec, current-principal DTO and Redis revocation/lockout adapters. Load account/session state through an Account interface, not its repository. Avoid a dependency cycle: Account's API exposes validation data; the shared token codec does not depend on Account implementation.
- Other modules consume `CurrentPrincipal(accountId, role, familyId)`; CUSTOMER operations use that account's matching customer ID. Resource services still enforce order/review/notification ownership and Premium eligibility.

Use Spring Security's filter chain and `PasswordEncoder`; do not hand-write password cryptography. Proposed Argon2id via Spring's encoder, with the recorded initial parameters stored in the encoded hash and a target-environment hash/match smoke check; extensive benchmarking is later (§2.1). Preserve the SRS registration rules; never truncate passwords silently. Dependency versions must match Tai's pinned Spring Boot build, not an unpinned “latest” dependency [E6].

## 4. Token format and storage

Proposed JWE profile: a maintained JOSE library such as Nimbus JOSE+JWT, compact JWE, `alg=dir`, `enc=A256GCM`, fixed application token type and allowlisted `kid`. Use a cryptographically random 256-bit encryption key supplied outside Git. Authenticated encryption is essential; base64 encoding is not encryption. No nested JWS is required by this plan for one trusted issuer/validator application [E1].

Required claims: `iss`, `aud`, `sub` (account UUID), `role`, `sid` (= `family_id`), `jti` (fresh random ID), `iat`, `exp`, `auth_version`, and a token-purpose claim equal to `ACCESS`. Google sessions additionally include minimal verified provider-derived identity, e.g. `provider=GOOGLE` and `provider_subject`, satisfying U01. Never place passwords, refresh tokens, passport data or Premium entitlement in the payload.

Validation allowlists algorithm/encryption/type/key, authenticates the ciphertext, checks issuer/audience/purpose and timestamps, then checks account status/version/role, family ownership/validity and Auth Redis. Proposed maximum 30-second clock skew; bound revocation TTL through that allowance. Reject unknown keys, malformed/oversized tokens and tokens belonging to another environment. Frontend treats JWE as opaque; it cannot decode roles from ciphertext.

Access expiry is `min(now + 900s, family expiry)`. Key rotation keeps previous decryption keys only through the last possible token expiry plus skew; issuing uses the active key. Compromised keys are removed immediately, forcing affected users to reauthenticate. Keys must be distinct from Google, Stripe and CP–PP secrets.

| Location | Exact existing fields/keys and purpose |
|---|---|
| PostgreSQL `account` | `account_id`, `password_hash`, `auth_method`, `role`, `status`, `auth_version`; normalization uses `email_normalized` and `phone_e164`. |
| PostgreSQL `refresh_token` | `refresh_token_id`, `account_id`, `family_id`, `token_hash`, `issued_at`, `expires_at`, `revoked_at`, `replaced_by_id`. Only a SHA-256 hash of a random 32-byte opaque refresh token is stored. |
| Auth Redis `revoked:{jti}` | Denies a particular JWE until its expiry plus clock allowance. Check on every authenticated request. |
| Auth Redis `login-fail:{account_id}` | Sliding-window failure timestamps, with unique attempt IDs; 60-second window. |
| Auth Redis `login-lock:{account_id}` | Lock deadline, 15-minute TTL; requests during a lock do not extend it. |
| Auth Redis SSO keys | Existing `sso-state:{state}` and `sso-ticket:{ticket}`, 10 minutes. Detailed consumption/browser binding belongs to #41. |

Keep `token_hash` uniqueness and the existing unique `replaced_by_id`. Proposed migration indexes: `(account_id, family_id)` and a partial unique index on `(family_id) WHERE revoked_at IS NULL` so only one unrevoked leaf exists per session. Revoke the predecessor before inserting its replacement in the same transaction. No new logical entity is proposed; document indexes with the implementation migration.

## 5. Login and lockout

**Sprint 3 ingress rule.** Apply a separate limit before account lookup or password verification, including unknown accounts. Initial proposal for staging: admit 20 login attempts per source in a rolling 60 seconds. Reject excess attempts with `429 LOGIN_RATE_LIMITED` and integer `Retry-After` seconds until capacity returns. They never change the account failure window. Use the direct client address or an address supplied by the configured trusted proxy after stripping client-provided forwarding headers. Ensure clients cannot bypass the limit by using another public entry point. Limit state must expire and have a bounded size. Use the same JSON error shape at the ingress.

**Residual risk.** Five admitted wrong passwords can still lock a known account for 15 minutes. The source limit slows repeated lockouts across many accounts but cannot prevent a targeted or distributed lockout. Shared networks can also throttle unrelated users. Test this starting value on the campus network and adjust it independently of the required account rule [E2].

1. Validate shape/length and normalize identifiers exactly as registration does. Public registration always creates CUSTOMER; client-supplied roles are rejected.
2. Resolve email or phone to `account_id`. Unknown users follow a comparable password-verification path with a dummy hash and receive generic `401 INVALID_CREDENTIALS`; never use raw identifiers as unbounded Redis keys.
3. Check Auth Redis lock before costly password verification. A locked account returns `423 ACCOUNT_LOCKED`, a safe message and `Retry-After` seconds. The status can reveal that an account exists; retain this contract behavior deliberately and mitigate with throttling.
4. Verify the password only for a LOCAL account. Match accepted #58: a correct password for `PENDING_ACTIVATION`, with no active lock, returns `403 ACCOUNT_NOT_ACTIVATED` without counting a password failure. Wrong passwords, unknown/disabled accounts and password attempts against SSO-only accounts use generic `401 INVALID_CREDENTIALS`. None receives tokens. Do not count infrastructure failures as wrong passwords.
5. Record failed password outcomes with one atomic Redis script: discard timestamps at/before `now-60s`, insert the unique attempt, count, and set the lock on the fifth failure. Use Redis time and server-generated attempt IDs. Failure 5 returns 423; failures 1–4 return 401. No fixed-window counter that misses a burst spanning a minute boundary.
6. Successful login also atomically rechecks lock state and clears the failure set before issuance. Concurrent outcomes are ordered by those scripts: a lock committed first blocks that success. A password lock gates new local logins; it does not revoke already-issued sessions or block Google authentication. Existing requests may finish; no claim of global instantaneous cancellation.
7. In a DB transaction, lock the account row, recheck ACTIVE/LOCAL status and create the refresh family. Return tokens only after commit. If any required dependency is unavailable, issue no session and return controlled 503.

After 15 minutes, the lock expires and a fresh failure window begins. Blocked attempts neither add failures nor extend the timer. Recovery needs no password-reset feature. Staff do not clear locks through an undocumented public endpoint. [E2] informs the account-based counter and the recovery tradeoff; the numeric rules above come from the SRS and S3.

## 6. Refresh, reuse and logout transactions

**Refresh:** hash the presented opaque token, find its row, acquire a PostgreSQL row lock on its account, then re-read token/family state under that lock. All login/refresh/logout/account-security mutations use the same account-lock ordering. This serializes mutations across replicas without relying on an in-process Java lock; the tradeoff is serialization of sessions for the same account.

- Unknown token: 401, no family information disclosed.
- Expired or revoked token: 401. A known replaced token indicates reuse: revoke every live row in that family, commit, then return 401. Do not throw an exception that accidentally rolls back the revocation.
- Valid token: recheck account ACTIVE, retire the old row, insert a new hash with the same `family_id` and absolute `expires_at`, and set the old `replaced_by_id`, atomically. Generate the new access token using current account values. Send the body/cookie only after successful commit.
- Never delete old family rows immediately: retain lineage at least through family expiry plus the maximum access lifetime/skew so reuse remains detectable. Apply bounded cleanup after that retention period.

Two concurrent uses of the same token cannot both succeed. Under strict S6, the second use revokes the family, even if it was an accidental duplicate. If commit succeeds but the response/cookie is lost, retrying the old token ends that session and requires login. This favors replay detection over seamless recovery; RFC 9700 explains the same replay-detection tradeoff [E3].

**CSRF during rotation.** An ordinary same-family refresh validates Origin and CSRF and rotates only the refresh credential. Keep the existing readable `XSRF-TOKEN` so the immediate retry can send `X-XSRF-TOKEN` without a second bootstrap. Configure this as session continuation. If the security framework clears CSRF during refresh, issue the replacement cookie in that response before any replay. Login, successful SSO exchange and logout clear the prior CSRF state. Await `GET /auth/csrf` again before the next browser write [E5].

**Logout:** authenticate the bearer token, lock its account and revoke all active refresh rows in that `sid` in PostgreSQL; write `revoked:{jti}` in Auth Redis; clear the cookie and return 204 after both steps succeed. Verify the cookie, if present, belongs to that same family before clearing it; a stale tab must not erase a newer login's cookie. Other device families remain active.

The request guard also requires a live, unexpired refresh row for the token's `sid`. Therefore every access token in a revoked family is rejected, including older access tokens whose individual `jti` was not enumerated. Read this state from the authoritative database, not a lagging replica. Ordinary refresh leaves one active row and does not invalidate otherwise valid access tokens in that family.

PostgreSQL and Redis do **not** share an atomic transaction. Revoke in PostgreSQL first. If Redis fails afterward, durable family revocation still blocks access, but return 503 rather than claim successful completion of both operations. Retry logout through a narrow cleanup path accepting an otherwise valid, unexpired JWE from an already-revoked family; it performs only idempotent revocation/cookie cleanup, never business authorization. Use the bounded recovery in §7 for access expiry. A local UI reset alone cannot establish server revocation. A cookie-only logout extension is outside this proposal.

Security changes that increment `account.auth_version` must revoke all refresh families in that same DB transaction, otherwise an old refresh token could obtain a new access token at the new version. Check current status/version on each request. This adds DB traffic but avoids inventing a distributed auth cache invalidation protocol for this milestone.

## 7. Browser session proposal and exact contract changes

The frontend now merged on `dev` stores both tokens in memory and refreshes with `{refreshToken}`. It already scopes `refreshInFlight` and response application to a session generation, but reload still loses both tokens. Preserve those race guards when migrating to cookies; do not silently implement cookies against the current JSON client.

Recommended browser deployment: one HTTPS origin. External `/api/auth/...` forwards to backend `/auth/...`; Vite uses the same mapping in development. Refresh cookie: `__Host-rs-refresh`, `HttpOnly`, `Secure`, `SameSite=Lax`, `Path=/`, no `Domain`, Max-Age no longer than remaining family lifetime. Lax supports external navigation back to the app; SameSite is defense in depth, not the complete CSRF policy. A separately named, explicitly dev-only localhost HTTP cookie may omit Secure; never weaken the deployed cookie automatically from untrusted forwarded headers.

Access token remains memory-only. Neither token belongs in localStorage/sessionStorage, URLs or logs. HttpOnly limits direct script access to refresh credentials but does not make XSS harmless [E4].

| Endpoint | Proposed browser contract delta requiring review |
|---|---|
| `POST /auth/login`, `/auth/sso/session`, `/auth/sso/register` | Keep access-token fields and role in JSON; remove `refreshToken` from JSON; set refresh cookie. |
| `POST /auth/refresh` | Read cookie instead of body credential; rotate cookie; return `{accessToken, tokenType, expiresIn, role}`. Adding `role` enables memory bootstrap because JWE is opaque. |
| `POST /auth/logout` | Keep bearer identity requirement; clear matching refresh cookie after revocation, with the same cookie attributes. |
| New `GET /auth/csrf` | Force deferred CSRF token creation/cookie issuance; return `{headerName: "X-XSRF-TOKEN", cookieName: "XSRF-TOKEN"}` with no-store. No application session is created. |

Do not support an accidental fallback accepting refresh credentials from either JSON or cookies. Choose and document one browser contract; update frontend services, MSW fixtures, API examples and tests together. If reviewers retain the current JSON contract, persistent session recovery remains unresolved; memory-only re-login is the explicit temporary behavior.

Use Spring Security CSRF protection for browser writes, including login, refresh, logout and SSO ticket exchanges. Use `CookieCsrfTokenRepository.withHttpOnlyFalse()` with the compatible Spring SPA request handler. `GET /auth/csrf` forces the deferred token to load/save its host-only `XSRF-TOKEN` cookie; the FE reads that **plain cookie token** and sends `X-XSRF-TOKEN`. Do not copy a potentially XOR-masked request-attribute token into a header resolver expecting the plain value. This readable CSRF cookie is not the HttpOnly refresh credential. Bootstrap again after authentication/logout clears CSRF state; test the first subsequent write as well as a rejected mismatched token. Also validate exact allowed Origin on browser POSTs; reject absent/untrusted Origin for those routes. Same-origin deployment needs no broad CORS; where development CORS is required, allow exact origins and credentials, never wildcard credentials [E5].

Scope CSRF/Origin by route and trust boundary: Stripe's exact webhook route is exempt and requires its raw-body signature. Unknown routes remain denied. Do not disable CSRF globally. The Provider Portal has no REST route (22 Dec).

On page load, including return from Stripe: bootstrap CSRF, attempt one cookie refresh, then hydrate Auth state before protected route decisions. A refresh 401 during bootstrap sets anonymous state: keep public browsing usable and show login only for a protected destination, preserving a validated relative return route. A failed CSRF bootstrap or a guaranteed pre-commit 503 can show retryable unavailability without pretending credentials are invalid; public pages may still render, while protected identity remains unresolved. A **sent refresh with an unknown outcome** instead uses S6's fresh-sign-in recovery below, not blind replay. The HTTP interceptor never retries auth or SSO errors. The explicit logout operation below owns the only exception. Refresh once for an expired access token; do not refresh on 403 Premium/ownership rejection or 423 lockout.

Sprint 3 supports **one active browser tab**: serialize refresh in that tab and use a session generation so a late response cannot restore a logged-out UI or replace a newer login. Serialize session-changing login/logout/SSO operations against an in-flight refresh as well: ignoring stale JSON does not undo a late `Set-Cookie`. Do not blindly retry refresh after a timeout: commit may already have occurred. A transport failure with unknown commit/cookie outcome ends automatic refresh/replay for that attempt and prompts fresh sign-in; a documented pre-commit 503 may be retried explicitly. Neither case means business/payment success. Cross-tab Web Locks/coordinator fallback is **later**; multiple tabs sharing a rotating cookie can invalidate the family under S6 and require re-login, so do not promise multi-tab recovery.

Use one queue for session-changing requests. After ambiguous refresh, stop background/bootstrap refresh on the sign-in recovery route; do not overlap a replacement login with the unresolved request. Explicitly abort/settle its transport before recovery and test late cookie responses; never claim that a generation check alone cancels a server commit or browser cookie write.

**Sign-out after access expiry.** In that queue, enter a signing-out state. Pause socket recovery, discard queued business retries, and ignore late protected responses while sign-out is pending or unconfirmed. Keep the session generation fixed until the operation finishes. A `204` clears local auth and customer state. Only a pre-handler `401 ACCESS_TOKEN_EXPIRED` on logout can trigger one cookie refresh and one retry of logout with the new bearer and the current CSRF cookie read afresh. Verify the expired JWE’s integrity, purpose and family against the presented cookie before returning that recoverable code. A mismatched family gets a non-recoverable `401 ACCESS_TOKEN_INVALID` and no cookie change. An expired JWE never authorizes a request. Abort a stale operation if the generation changes. Never refresh for any other logout error or recursively retry a second 401.

- A definitive `401 REFRESH_TOKEN_INVALID` ends local use of that session. Clear local state without claiming a successful remote revocation.
- If logout itself returns 503 or its reply is lost, hide protected data and show “Sign-out didn’t finish. Try again.” Allow explicit same-generation cleanup using the same still-valid bearer under §6. A lost successful logout may have cleared CSRF, so bootstrap it again before cleanup. Never switch sessions to retry.
- A confirmed pre-commit refresh 503 allows a user-initiated retry. An ambiguous refresh requires fresh sign-in under S6. For a family mismatch or a second 401, stop and ask the user to re-establish the intended session. Keep protected data hidden and never report successful logout in these cases.

Outside sign-out, retry a business request at most once after an authentication-layer 401 that occurred before its handler ran, and only if its original session generation is still current. Never replay account A's request under account B. Preserve its original body and `Idempotency-Key`; never regenerate a booking/payment key. Session restoration does not prove a payment succeeded: fetch `GET /orders/{id}` or `GET /subscriptions/me`. Restoring a lost payment-attempt key remains Booking/Payment's responsibility; do not create a fresh charge just because the browser returned from Stripe.

## 8. Endpoint access matrix

These are backend routes, without the browser proxy's `/api` prefix. Policy defaults to deny. Tai confirmed **guest browsing is allowed**; sign-in is required from the quote/order flow onwards. Match methods as well as paths; do not `permitAll('/auth/**')`.

| Routes | Required authorization |
|---|---|
| `POST /auth/register`, `POST /auth/login`, `GET /auth/activate`, `GET /countries` | No application bearer; validation/throttling apply. Login/register POSTs require browser CSRF/origin checks. Activation requires its single-use token. |
| `GET /auth/sso/google`, `GET /auth/sso/google/callback` | No CP bearer; callback needs verified state/code/PKCE and Google ID-token validation (#41). |
| `POST /auth/sso/session`, `POST /auth/sso/register` | One-time SSO ticket plus browser CSRF/origin checks; not anonymous trust. |
| `GET /auth/csrf` (proposed) | Public bootstrap, no-store, strict origin/CORS policy. |
| `POST /auth/refresh` | Valid refresh cookie and CSRF/origin; no current access token needed. |
| `POST /auth/logout` | Current bearer or narrowly scoped revoked-family cleanup described above; CSRF/origin applies. |
| `GET /cities`, `GET /search`, `GET /providers/{providerId}/rooms` | Public guest browsing (Tai accepted), with bounded parameters/ingress throttling; backend supplies partner credentials. Quotes/orders require CUSTOMER authentication. |
| `GET /providers/{id}/rating-stats` | Keep the CUSTOMER bearer for the CP page, consistent with #36. Guests see rooms and “Sign in to see ratings”. Skip the ratings request until authenticated. PP asks over Kafka. |
| `GET/PUT /customers/me`, `POST /customers/me/avatar` | CUSTOMER; own profile only. |
| `POST /subscriptions`, `GET /subscriptions/me` | CUSTOMER; own subscription/purchase. Buying Premium must not require existing Premium. |
| `GET /events`, `GET /events/favorites`, `POST /events/{id}/favorite` | CUSTOMER plus current Premium eligibility from the module interface. Favourites-list route accepted in #57; pending coordinated contract sync. |
| `DELETE /events/{id}/favorite` | CUSTOMER; remove only the caller's favourite, including after Premium expires. Absent favourite returns 204. No current-Premium gate, per #57. |
| `GET`, `POST /admin/events`, `PUT /admin/events/{id}` | ADMIN only, no customer profile assumed. |
| `POST /reviews`, `GET /reviews/me`, `PUT/DELETE /reviews/{id}` | CUSTOMER plus ownership and booking eligibility where required. |
| `GET /bookings/me`, `POST /orders`, `GET /orders/{id}`, `POST /orders/{id}/cancel`, `POST /payments` | CUSTOMER plus own-resource checks; preserve contract idempotency and cancellation rules. |
| `GET /notifications`, `POST /notifications/{id}/read` | CUSTOMER, own inbox/notification only. |
| `WS /ws/notifications` | No delivery before access-token authentication; fixed server-derived customer destination; reauthentication/expiry/logout policy in #42. Browser WebSocket cannot assume arbitrary Authorization headers. |
| `POST /webhooks/stripe` | Stripe signature over raw body, replay/idempotency controls; neither customer bearer nor browser CSRF. |
| `POST /auth/activation/resend` | No application bearer; browser CSRF/origin checks and a rate limit. The answer is the same whether the account exists or not (#159). |
| Health endpoint from #26 | Minimal liveness can be public; detailed health, metrics, Swagger and other actuator routes restricted/disabled in deployment. |
| Everything else | Deny until explicitly classified. |

### 8.1 Partner credentials and retry boundaries

Team 11 provisions CP's Kafka SASL/SCRAM username/password, used **over TLS with broker hostname/certificate verification** once they turn it on (until then `SASL_PLAINTEXT` inside the Tailscale network, 28 Dec). Supply those credentials through local ignored `.env` files or deployment environment/secret injection only. Commit placeholders in `.env.example`, never real credentials; redact them from configuration dumps, errors, tracing and logs. Keep them server-side, separate from CP JWE keys and customer sessions; never put them in frontend `VITE_*` variables. Topic permissions must allow each request handler to read requests and publish replies; the exact per-topic ACL agreement is tracked in #37/#38, not inferred from the obsolete own-request/own-reply shorthand.

Squad meeting #3 / agreement K3: wait **5 seconds** for a reply, then resend at most **3 times**, with waits **1, 3 and 9 seconds**, retaining the same `messageId` and `correlationId`. The receiver replays its stored reply instead of repeating work. After the final reply window, ordinary requests report partner unavailability and ignore late replies; event requests remain durable and are retried later. CP's on-screen search/room-list request stops waiting after the initial 5 seconds and returns `504 PARTNER_TIMEOUT`; this UI deadline does not rewrite the partner transport policy. The request coordinator owns terminal state and late-reply handling; no late result may write a completed HTTP response. Payment/booking ambiguity still follows its domain recovery protocol, never a fresh charge or booking with new identifiers. #37/#38 repeat the partner rule; internal outbox retry delays are a different policy.

## 9. Failure behavior and acceptance evidence

Reuse existing `{code, message, details}` errors. Proposed additions: `INVALID_CREDENTIALS` (401), `ACCOUNT_NOT_ACTIVATED` (403 only after correct pending-account password, as accepted in #58), `ACCESS_TOKEN_EXPIRED` (401, refreshable), `ACCESS_TOKEN_INVALID` (401), `ACCOUNT_LOCKED` (423 + Retry-After), `LOGIN_RATE_LIMITED` (429 + Retry-After), `AUTH_DEPENDENCY_UNAVAILABLE` (503), `CSRF_INVALID` (403). Keep contract `REFRESH_TOKEN_INVALID` and SSO codes. Do not expose keys, token contents, hashes, stack traces or account details in errors/logs.

Auth Redis unavailable: fail closed for login and authenticated operations needing revocation checks; return 503, not 401. PostgreSQL unavailable: likewise no authenticated access or token issuance. Redis restart/data loss: DB family state still blocks logged-out sessions, but failure counters/locks may be lost. Configure dedicated Redis persistence/no-eviction and bounded keys; test restart behavior and disclose any loss window. This is not a crash-proof or exactly-once claim.

Use an injected clock for boundary tests and real PostgreSQL/Redis integration tests for transactions/scripts. Test at least:

| Evidence | Pass condition |
|---|---|
| Identity and status | Email/phone reach same account; inactive/disabled/SSO-password login denied; client cannot choose ADMIN. |
| JWE validation | Correct token accepted; altered tag, wrong key/alg/aud/iss/purpose, expired token and stale auth_version rejected. |
| Lockout | Mixed email/phone failures 1–4 give 401, fifth in 60s gives 423; sliding boundary/concurrency tested; blocked requests do not extend 15-minute expiry. |
| Source limit | Reject attempt 21 within the proposed window even across identifiers. Check Retry-After, no account-counter change on 429, independent sources, spoofed forwarding headers and recovery after expiry. |
| Issuance | Distinct login families; only hashes stored; no token response after failed DB commit. |
| Rotation/reuse | One replacement; old-token replay commits full-family revocation; two concurrent refreshes cannot leave two live leaves. Other device remains active. |
| Logout | Verify family-wide revocation, DB-first partial failure and unrelated-cookie protection. Expired bearer → one refresh → one logout retry. Cover invalid refresh, 503, lost responses, family mismatch, generation change and a second 401 without loops or false success. |
| Security change | auth_version bump and all-family revocation commit together; old refresh cannot resurrect access. |
| Browser | Cold guest `/search` stays public after a startup refresh 401 or outage; protected routes await auth. Reload/Stripe return restores session; role hydrates without decrypting JWE; CSRF/origin attacks rejected; token not in storage/URL/logs. |
| Browser handoff | A guest provider page requests rooms only. A signed-in customer also gets ratings. Verify the first protected write after refresh without an extra CSRF fetch, and fresh CSRF after login, SSO and logout. |
| Client races (Sprint 3) | Suppress a delayed business 401 and a late 200 during sign-out. Parallel 401s in one tab, refresh/login/logout races (including cookie writes), lost refresh response and 503 do not cause loops, cross-account replay or false success. Multi-tab coordination tests belong to later hardening. |
| Authorization | Cross-customer order/review/notification rejected; expired Premium rejected regardless of frontend state; PP credential cannot access customer endpoints. |
| Dependency recovery | Redis/DB disconnect and restart produce controlled failure; durable revoked families remain denied. |
| Dev isolation | #29 fake customer exists only in explicit dev mode; deployed profiles cannot enable it. |

These are planned tests, not passed results. Endpoint and transaction tests must precede integrating real payment/account UI behavior.

## 10. Review handoff and sources

Before calling #40 Done: Tai/Edward review the decisions; record their actual feedback and disposition; synchronize agreed contract changes; merge to `dev` through a linked PR; follow Review → Staging → Deployment → Done. This document-only card records Deployment N/A with a reason; implementation cards still need deployment evidence. This local document neither supplies team approval nor moves the card.

RoomScanner source snapshot: fetched `origin/dev` at `10f89a7` on 13 December 2026, including squad meeting #3, the accepted #58 Account/Profile addendum and #53 hosting proposal. The canonical contracts still need the coordinated changes described above.

- [CP SRS v1.2 §2.2](../../milestone%20requirement/CustomerPortalSRS_v1.2.md): normative login requirements.
- [Internal API contract §1–2 and endpoint index](../../api-contract/Team12_API_Contract_Internal.md): wire behavior and lifetime defaults.
- [Data dictionary §4, D9](../../diagram/m2_diagram/ERD%20docs/CP-data-dictionary.md): field names, storage and family lineage.
- [Backend container](../../diagram/m1_diagram/BE%20docs/CP-backend-container.md): Security/Account boundaries, Auth Redis and Premium separation.
- [Sprint 2 re-plan](../../meeting-minutes/sprint%20planning%20%232%20(05-12).md): scope, handoffs and refresh-storage question.
- Frontend sources rechecked on this `dev` snapshot: `frontend/src/shared/state/authStore.js` and `frontend/src/shared/http/httpClient.js`. They include generation-scoped refresh but still use the JSON refresh token. This inspection is not a fresh runtime test.
- [Squad meeting #3](../../meeting-minutes/squad%20meeting%20%233%20(11-12).md), [team decisions](../../team-rules.md), and [accepted Account/Profile addendum](../../archive/api-contract/Account-Profile-Addendum-Proposed.md).

External sources consulted 11 December 2026; Spring CSRF and RFC 9700 rechecked 13 December. Recommendations above are CP design choices, not claims that these sources prescribe our exact schema:

- [E1 — RFC 7516, JSON Web Encryption](https://www.rfc-editor.org/rfc/rfc7516.html): authenticated encrypted token representation.
- [E2 — OWASP Authentication Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html): account throttling, generic errors and lockout tradeoffs.
- [E3 — RFC 9700 §4.14](https://www.rfc-editor.org/rfc/rfc9700.html#section-4.14): rotation and replay detection. Used as security guidance; CP's local login is not claimed to be a full OAuth authorization server.
- [E4 — OWASP Session Management Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Session_Management_Cheat_Sheet.html): browser storage and cookie protections.
- [E5 — Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html): cookie/SPA integration and token refresh after authentication/logout.
- [E6 — Spring Security Password Storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html): adaptive password encoding.

RentXE was read only, from local checkout commit `dff6b444950ac7f64c99e6925693820a8e0351ee` of [the reference repository](https://github.com/RMIT-VN-SEPT/sept-2026-team-project-group-7): `TokenService.java`, `AuthController.java`, `AuthInternalService.java` under `backend/src/main/java/com/rentxe/`. Useful examples are separating token code, cookies/CSRF, and refresh fingerprints. Its inspected refresh state is keyed per user in Redis, unlike CP's SQL per-session families; its route names, role policies and token lifetimes must not be copied. No reference files were changed or tests/app run; this is not a full RentXE security review or a statement about its latest remote development branch. This plan contains no copied RentXE implementation.
