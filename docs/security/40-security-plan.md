# Security implementation plan — issue #40

Status: **proposed for review**, 11 December 2026. Assignee: Minh. Reviewers: Tai (backend) and Edward (frontend). This is Sprint 2 design preparation for Sprint 3 implementation, not implemented security or team approval.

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

## 2. Decisions proposed for review

| ID | Proposed decision | Why / impact |
|---|---|---|
| S1 | Access token in frontend memory, sent as `Authorization: Bearer`; refresh token only in an HttpOnly cookie. | Preserves the bearer flow and restores login after reload/Stripe navigation; changes the current refresh JSON contract. |
| S2 | Each login creates a separate refresh `family_id`; absolute session lifetime is 7 days from login. | Multiple devices work independently. Rotation inherits the original expiry, avoiding unlimited sliding sessions. |
| S3 | Lock for 15 minutes from the fifth failure, without extending it on blocked attempts; automatic recovery. | Concrete, bounded recovery policy for M02; duration is a proposal, not a lecturer-specified value. |
| S4 | Check current account and live refresh-family state on each authenticated request, in addition to Redis JWE revocation. | Durable revocation survives Redis data loss; adds one indexed database read. No positive auth cache initially. |
| S5 | Same-origin browser deployment through a reverse proxy; `/api` is stripped before forwarding. | Fits the frontend proxy decision; simplifies cookies, CORS and CSRF. Backend contract routes stay `/auth/...`, not `/api/auth/...`. |
| S6 | Strict refresh reuse rejection, including ambiguous retries; no replay grace window. | Preserves contract reuse semantics; lost responses may force sign-in. Client must serialize refreshes. |

Tai reviews S2–S6 and the transaction/failure rules. Edward reviews S1/S5/S6, bootstrap, role restoration and retry behavior. These decisions must be agreed and synchronized into the contract before implementation depends on them. Existing contracts and diagrams are unchanged by this document.

## 3. Backend responsibilities

Suggested classes are implementation names, not new architecture containers:

- `account.controller`: validate transport DTOs, delegate, write cookies; no repository calls.
- `account.service.AuthService`: local authentication, token issuance, activation integration and refresh/logout orchestration. `SessionService` may be an internal collaborator.
- `account.repository`: account and refresh-token persistence. Transactions are owned by the service.
- `shared.security`: request authentication, JWE codec, current-principal DTO and Redis revocation/lockout adapters. Load account/session state through an Account interface, not its repository. Avoid a dependency cycle: Account's API exposes validation data; the shared token codec does not depend on Account implementation.
- Other modules consume `CurrentPrincipal(accountId, role, familyId)`; CUSTOMER operations use that account's matching customer ID. Resource services still enforce order/review/notification ownership and Premium eligibility.

Use Spring Security's filter chain and `PasswordEncoder`; do not hand-write password cryptography. Proposed Argon2id via Spring's encoder, with parameters benchmarked on the Docker target and stored in the encoded hash. Preserve the SRS registration rules; never truncate passwords silently. Dependency versions must match Tai's pinned Spring Boot build, not an unpinned “latest” dependency [E6].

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

1. Validate shape/length and normalize identifiers exactly as registration does. Public registration always creates CUSTOMER; client-supplied roles are rejected.
2. Resolve email or phone to `account_id`. Unknown users follow a comparable password-verification path with a dummy hash and receive generic `401 INVALID_CREDENTIALS`; never use raw identifiers as unbounded Redis keys. Add bounded source-IP throttling for unknown-user/password-spray traffic; this supplements, not replaces, the account counter.
3. Check Auth Redis lock before costly password verification. A locked account returns `423 ACCOUNT_LOCKED`, a safe message and `Retry-After` seconds. The status can reveal that an account exists; retain this contract behavior deliberately and mitigate with throttling.
4. Verify the password only for a LOCAL account. SSO accounts never gain password access. Inactive/disabled accounts cannot receive tokens. Do not count infrastructure failures as wrong passwords.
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

**Logout:** authenticate the bearer token, lock its account and revoke all active refresh rows in that `sid` in PostgreSQL; write `revoked:{jti}` in Auth Redis; clear the cookie and return 204 after both steps succeed. Verify the cookie, if present, belongs to that same family before clearing it; a stale tab must not erase a newer login's cookie. Other device families remain active.

The request guard also requires a live, unexpired refresh row for the token's `sid`. Therefore every access token in a revoked family is rejected, including older access tokens whose individual `jti` was not enumerated. Read this state from the authoritative database, not a lagging replica. Ordinary refresh leaves one active row and does not invalidate otherwise valid access tokens in that family.

PostgreSQL and Redis do **not** share an atomic transaction. Revoke in PostgreSQL first. If Redis fails afterward, durable family revocation still blocks access, but return 503 rather than claim successful completion of both operations. Retry logout through a narrow cleanup path accepting an otherwise valid, unexpired JWE from an already-revoked family; it performs only idempotent revocation/cookie cleanup, never business authorization. Expired bearer logout requires session recovery or re-login; do not claim server logout if only the UI was cleared. A cookie-only logout extension is outside this proposal.

Security changes that increment `account.auth_version` must revoke all refresh families in that same DB transaction, otherwise an old refresh token could obtain a new access token at the new version. Check current status/version on each request. This adds DB traffic but avoids inventing a distributed auth cache invalidation protocol for this milestone.

## 7. Browser session proposal and exact contract changes

The inspected frontend branch stores both tokens in memory and refreshes with `{refreshToken}`. Its per-tab `refreshInFlight` is useful, but reload loses both tokens. Do not silently implement cookies against that client.

Recommended browser deployment: one HTTPS origin. External `/api/auth/...` forwards to backend `/auth/...`; Vite uses the same mapping in development. Refresh cookie: `__Host-rs-refresh`, `HttpOnly`, `Secure`, `SameSite=Lax`, `Path=/`, no `Domain`, Max-Age no longer than remaining family lifetime. Lax supports external navigation back to the app; SameSite is defense in depth, not the complete CSRF policy. A separately named, explicitly dev-only localhost HTTP cookie may omit Secure; never weaken the deployed cookie automatically from untrusted forwarded headers.

Access token remains memory-only. Neither token belongs in localStorage/sessionStorage, URLs or logs. HttpOnly limits direct script access to refresh credentials but does not make XSS harmless [E4].

| Endpoint | Proposed browser contract delta requiring review |
|---|---|
| `POST /auth/login`, `/auth/sso/session`, `/auth/sso/register` | Keep access-token fields and role in JSON; remove `refreshToken` from JSON; set refresh cookie. |
| `POST /auth/refresh` | Read cookie instead of body credential; rotate cookie; return `{accessToken, tokenType, expiresIn, role}`. Adding `role` enables memory bootstrap because JWE is opaque. |
| `POST /auth/logout` | Keep bearer identity requirement; clear matching refresh cookie after revocation, with the same cookie attributes. |
| New `GET /auth/csrf` | Bootstrap a CSRF token for browser auth writes; return token/header name in JSON with no-store. No application session is created. |

Do not support an accidental fallback accepting refresh credentials from either JSON or cookies. Choose and document one browser contract; update frontend services, MSW fixtures, API examples and tests together. If reviewers retain the current JSON contract, persistent session recovery remains unresolved; memory-only re-login is the explicit temporary behavior.

Use Spring Security CSRF protection for cookie-backed auth writes, including login, refresh, logout and SSO ticket exchanges. Proposed `CookieCsrfTokenRepository` with SPA request handling from the compatible Spring Security version: issue a host-only CSRF cookie, require the matching token in `X-XSRF-TOKEN`, and refresh CSRF state after authentication/logout. Use the bootstrap JSON to supply the header token; it is not an authentication credential. Also validate exact allowed Origin on these browser POSTs; reject absent/untrusted Origin in the browser-only flow. Same-origin deployment needs no broad CORS; where development CORS is required, allow exact origins and credentials, never wildcard credentials. Explicitly exempt only the Stripe webhook from CSRF and validate its signature instead. Do not disable CSRF globally merely because some endpoints use bearer authentication [E5].

On page load, including return from Stripe: bootstrap CSRF, attempt one cookie refresh, then hydrate Auth state before protected route decisions. On 401, show login and preserve a validated relative return route; on 503/network failure, show retryable unavailability without pretending the credentials are invalid. Never refresh recursively on auth/SSO errors. Refresh once for an expired access token; do not refresh on 403 Premium/ownership rejection or 423 lockout.

Serialize refresh per tab and across tabs (proposed Web Locks for supported browsers, with a documented/tested coordinator fallback before claiming multi-tab support). The lock covers the request and cookie update; waiting tabs use the then-current cookie. Coordinate login/logout as well, and use a local session generation so a late refresh response cannot restore a logged-out UI. Do not blindly retry refresh after a timeout: commit may already have occurred.

Retry a business request at most once after an authentication-layer 401 that occurred before its handler ran. Preserve its original body and `Idempotency-Key`; never regenerate a booking/payment key. Session restoration does not prove a payment succeeded: fetch `GET /orders/{id}` or `GET /subscriptions/me`. Restoring a lost payment-attempt key remains Booking/Payment's responsibility; do not create a fresh charge just because the browser returned from Stripe.

## 8. Endpoint access matrix

These are backend routes, without the browser proxy's `/api` prefix. Proposed policy defaults to deny; confirm the public catalogue choices with Tai. Match methods as well as paths; do not `permitAll('/auth/**')`.

| Routes | Required authorization |
|---|---|
| `POST /auth/register`, `POST /auth/login`, `GET /auth/activate`, `GET /countries` | No application bearer; validation/throttling apply. Login/register POSTs require browser CSRF/origin checks. Activation requires its single-use token. |
| `GET /auth/sso/google`, `GET /auth/sso/google/callback` | No CP bearer; callback needs verified state/code/PKCE and Google ID-token validation (#41). |
| `POST /auth/sso/session`, `POST /auth/sso/register` | One-time SSO ticket plus browser CSRF/origin checks; not anonymous trust. |
| `GET /auth/csrf` (proposed) | Public bootstrap, no-store, strict origin/CORS policy. |
| `POST /auth/refresh` | Valid refresh cookie and CSRF/origin; no current access token needed. |
| `POST /auth/logout` | Current bearer or narrowly scoped revoked-family cleanup described above; CSRF/origin applies. |
| `GET /cities`, `GET /search`, `GET /providers/{providerId}/rooms` | Proposed public browsing, with bounded parameters/throttling; backend supplies partner credentials. |
| `GET /providers/{id}/rating-stats` | CUSTOMER bearer for internal use as the contract specifies; PP uses separately validated service auth/Kafka ingress. Never treat arbitrary `X-Service-Auth` as a customer session. |
| `GET/PUT /customers/me`, `POST /customers/me/avatar` | CUSTOMER; own profile only. |
| `POST /subscriptions`, `GET /subscriptions/me` | CUSTOMER; own subscription/purchase. Buying Premium must not require existing Premium. |
| `GET /events`, `POST/DELETE /events/{id}/favorite` | CUSTOMER plus current Premium eligibility from the module interface. |
| `POST /admin/events`, `PUT /admin/events/{id}` | ADMIN only, no customer profile assumed. |
| `POST /reviews`, `GET /reviews/me`, `PUT/DELETE /reviews/{id}` | CUSTOMER plus ownership and booking eligibility where required. |
| `GET /bookings/me`, `POST /orders`, `GET /orders/{id}`, `POST /orders/{id}/cancel`, `POST /payments` | CUSTOMER plus own-resource checks; preserve contract idempotency and cancellation rules. |
| `GET /notifications`, `POST /notifications/{id}/read` | CUSTOMER, own inbox/notification only. |
| `WS /ws/notifications` | No delivery before access-token authentication; fixed server-derived customer destination; reauthentication/expiry/logout policy in #42. Browser WebSocket cannot assume arbitrary Authorization headers. |
| `POST /webhooks/stripe` | Stripe signature over raw body, replay/idempotency controls; neither customer bearer nor browser CSRF. |
| Health endpoint from #26 | Minimal liveness can be public; detailed health, metrics, Swagger and other actuator routes restricted/disabled in deployment. |
| Everything else | Deny until explicitly classified. |

## 9. Failure behavior and acceptance evidence

Reuse existing `{code, message, details}` errors. Proposed additions: `INVALID_CREDENTIALS` (401), `ACCESS_TOKEN_EXPIRED` (401, refreshable), `ACCESS_TOKEN_INVALID` (401), `ACCOUNT_LOCKED` (423 + Retry-After), `AUTH_DEPENDENCY_UNAVAILABLE` (503), `CSRF_INVALID` (403). Keep contract `REFRESH_TOKEN_INVALID` and SSO codes. Do not expose keys, token contents, hashes, stack traces or account details in errors/logs.

Auth Redis unavailable: fail closed for login and authenticated operations needing revocation checks; return 503, not 401. PostgreSQL unavailable: likewise no authenticated access or token issuance. Redis restart/data loss: DB family state still blocks logged-out sessions, but failure counters/locks may be lost. Configure dedicated Redis persistence/no-eviction and bounded keys; test restart behavior and disclose any loss window. This is not a crash-proof or exactly-once claim.

Use an injected clock for boundary tests and real PostgreSQL/Redis integration tests for transactions/scripts. Test at least:

| Evidence | Pass condition |
|---|---|
| Identity and status | Email/phone reach same account; inactive/disabled/SSO-password login denied; client cannot choose ADMIN. |
| JWE validation | Correct token accepted; altered tag, wrong key/alg/aud/iss/purpose, expired token and stale auth_version rejected. |
| Lockout | Mixed email/phone failures 1–4 give 401, fifth in 60s gives 423; sliding boundary/concurrency tested; blocked requests do not extend 15-minute expiry. |
| Issuance | Distinct login families; only hashes stored; no token response after failed DB commit. |
| Rotation/reuse | One replacement; old-token replay commits full-family revocation; two concurrent refreshes cannot leave two live leaves. Other device remains active. |
| Logout | Current and older access tokens of family rejected; refresh denied; retry safe after DB-success/Redis-failure; unrelated family/cookie preserved. |
| Security change | auth_version bump and all-family revocation commit together; old refresh cannot resurrect access. |
| Browser | Reload/Stripe return restores session; role hydrates without decrypting JWE; CSRF/origin attacks rejected; token not in storage/URL/logs. |
| Client races | Parallel 401s, two tabs, refresh/logout race, lost refresh response and 503 do not cause loops or false success. |
| Authorization | Cross-customer order/review/notification rejected; expired Premium rejected regardless of frontend state; PP credential cannot access customer endpoints. |
| Dependency recovery | Redis/DB disconnect and restart produce controlled failure; durable revoked families remain denied. |
| Dev isolation | #29 fake customer exists only in explicit dev mode; deployed profiles cannot enable it. |

These are planned tests, not passed results. Endpoint and transaction tests must precede integrating real payment/account UI behavior.

## 10. Review handoff and sources

Before calling #40 Done: Tai/Edward review the decisions; record their actual feedback and disposition; synchronize agreed contract changes; merge through a linked PR; follow the team's board workflow. This local document neither supplies their approval nor moves the card.

RoomScanner source snapshot: `54d93032b5bfd386273eaab5f376bb8a97e6ad6e` on fetched `origin/main`.

- [CP SRS v1.2 §2.2](../milestone%20requirement/CustomerPortalSRS_v1.2.md): normative login requirements.
- [Internal API contract §1–2 and endpoint index](../api-contract/Team12_API_Contract_Internal.md): wire behavior and lifetime defaults.
- [Data dictionary §4, D9](../diagram/ERD%20docs/CP-data-dictionary.md): field names, storage and family lineage.
- [Backend container](../diagram/BE%20docs/CP-backend-container.md): Security/Account boundaries, Auth Redis and Premium separation.
- [Sprint 2 re-plan](../meeting-minutes/sprint%20planning%20%232%20(05-12).md): scope, handoffs and refresh-storage question.
- Frontend source inspected on `origin/feature/27-frontend-skeleton` at `58fea34639ef00f6ed291cd6ed1cd9e41c026179`: `frontend/src/shared/state/authStore.js` and `frontend/src/shared/http/httpClient.js`; it is a feature branch, not verified merged implementation.

External sources consulted 11 December 2026; recommendations above are CP design choices, not claims that these sources prescribe our exact schema:

- [E1 — RFC 7516, JSON Web Encryption](https://www.rfc-editor.org/rfc/rfc7516.html): authenticated encrypted token representation.
- [E2 — OWASP Authentication Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html): account throttling, generic errors and lockout tradeoffs.
- [E3 — RFC 9700 §4.14](https://www.rfc-editor.org/rfc/rfc9700.html#section-4.14): rotation and replay detection. Used as security guidance; CP's local login is not claimed to be a full OAuth authorization server.
- [E4 — OWASP Session Management Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Session_Management_Cheat_Sheet.html): browser storage and cookie protections.
- [E5 — Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html): cookie/SPA integration and token refresh after authentication/logout.
- [E6 — Spring Security Password Storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html): adaptive password encoding.

RentXE was read only, from local checkout commit `dff6b444950ac7f64c99e6925693820a8e0351ee` of [the reference repository](https://github.com/RMIT-VN-SEPT/sept-2026-team-project-group-7): `TokenService.java`, `AuthController.java`, `AuthInternalService.java` under `backend/src/main/java/com/rentxe/`. Useful examples are separating token code, cookies/CSRF, and refresh fingerprints. Its inspected refresh state is keyed per user in Redis, unlike CP's SQL per-session families; its route names, role policies and token lifetimes must not be copied. No reference files were changed or tests/app run; this is not a full RentXE security review or a statement about its latest remote development branch. This plan contains no copied RentXE implementation.
