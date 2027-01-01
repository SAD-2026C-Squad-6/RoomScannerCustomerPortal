# Google SSO build plan — issue #41

Status: **revised 14 December 2026**. Tai accepted verified email and no automatic linking. [Edward approved the previous revision and raised four follow-ups](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/50#pullrequestreview-6319644963). This revision needs review by Tai and Edward, especially the pending-registration policy. Assignee: Minh.

> **State on 1 Jan 2027:** built and on `dev` since 28 Dec (#128, PR #100), and tried with real Google accounts in local Docker ([google-sign-in.md](../../setup/google-sign-in.md)). The text below is the plan of 14 December.

This document fulfils the design scope of [#41](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/41): code flow, one-time tickets, session/registration endpoints and a sandbox credentials plan. No Google project has been created, no credentials issued, and no SSO implementation or runtime test is claimed. [Security plan #40](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/blob/docs/40-security-plan/docs/security/40-security-plan.md) has backend acceptance of S1–S6 from Tai; the #49 follow-ups and #59 contract changes still need agreement before integration.

## 1. Existing M1 contract and scope

Keep the selected Google authorization-code flow and these backend paths:

| Endpoint | Existing purpose |
|---|---|
| `GET /auth/sso/google` | Start Google sign-in; redirect browser to Google. |
| `GET /auth/sso/google/callback` | Receive code/state; backend exchanges code and verifies Google ID token. |
| `POST /auth/sso/session` | Exchange `{ticket}` for a CP session for an existing Google-linked account. |
| `POST /auth/sso/register` | Exchange ticket plus missing profile fields for a new SSO account and CP session. |

The frontend success route is `/auth/sso/result?ticket=...&next=LOGIN|REGISTER`. Failure redirects carry only `?error=SSO_FAILED`, `?error=SSO_UNAVAILABLE` or `?error=SSO_ACCOUNT_CONFLICT` (§5). Reject mixed, unknown or repeated parameters and show a generic restart action without exchanging a ticket. Google tokens stay on the backend. Successful local and Google authentication share the CP JWE and refresh lifecycle.

CP-REG-U01/U02 require the selected provider, persistent profile, missing-field prompts, no local password and no local-email validation for SSO registration. CP-LOGIN-U01/U02 require application JWE containing verified provider-derived identity, CP user ID and role, plus refresh support. Account sharding is not selected.

## 2. Decisions and phased delivery

| Phase | Work / evidence |
|---|---|
| Sprint 3 preparation | Agree #40 cookie/CSRF transport with Edward; keep local auth and SSO using one session interface. Minh prepares the sandbox checklist only. Confirm project ownership and origins with Tai before creating resources. Edward checks callback and result UX. Do not turn the current SSO placeholder into an unvalidated login. |
| Sprint 4 required SSO | Exact redirects; code + PKCE/state/nonce validation; browser-bound one-time tickets; verified-email registration; no automatic account linking; required profile collection; CP JWE/refresh session; error/restart UX; sandbox smoke and §8 tests. Protocol validation, secret hygiene and single-use semantics are required, not later hardening. |
| Later | Multiple simultaneous browser tabs/flows, account linking, protected-route return destinations, additional providers and advanced abuse/performance tuning. No extra Google scopes, provider-token persistence or invented account columns. |

Tai’s policy decisions remain the basis of the plan. Edward’s follow-ups are reflected in §§3–6. The matching contract and mock updates must be coordinated before implementation.

| Decision | Proposed behavior / consequence |
|---|---|
| Browser binding | Bind state and ticket to a random HttpOnly pre-login browser cookie; knowing a ticket or state alone is insufficient. |
| One active flow | Starting another Google flow in the same browser replaces its binding cookie; the older flow fails safely. Multiple simultaneous SSO tabs are not supported initially. |
| OIDC nonce | Generate and verify a nonce in addition to existing state and PKCE S256. |
| No automatic linking | Identify by `provider=GOOGLE` + Google `sub`, never by matching email. An email collision with a different account needs a separate future linking design. |
| First-use consumption | Validate binding and purpose, then perform non-mutating checks before consuming a REGISTER ticket. Consume atomically before database mutation. After consumption or an ambiguous result, restart Google sign-in. |
| Transport dependency | Recommend the #40 HttpOnly refresh cookie and memory-only access token. This changes existing JSON responses and requires coordinated contract/frontend edits. |

Tai reviews the trust/transaction rules; Edward reviews restart UX and browser behavior. The first-use rule exposes a contract wording issue: `SSO_ALREADY_REGISTERED` currently says to use `/auth/sso/session`, but a consumed ticket cannot be reused there. Proposed resolution: start a fresh Google flow, which will issue a LOGIN ticket. Do not silently make tickets reusable to satisfy that sentence.

## 3. Backend responsibilities and transient records

Use Account controllers/services/repositories and the shared security adapters from #40. Proposed `GoogleSsoService` orchestrates the flow; a Google OIDC adapter handles provider traffic/validation; a Redis adapter owns atomic state/ticket operations. Controllers do not access repositories. Session issuance delegates to the same Account session service as password login.

Prefer Spring Security OAuth2/OIDC client components for protocol validation, configured for CP's paths and Redis authorization-request storage. Customize authorization request resolution, callback handling and success/failure handlers; default Spring login URLs and automatic application-session login must not bypass the ticket exchange. Do not maintain a second, hand-written ID-token validator. Pin dependencies to the backend build and prove the customization with tests [E3].

Proposed random values: 32 cryptographically random bytes each for state, nonce, ticket and browser binding, base64url encoded. Keep raw state/ticket out of logs. Redis key suffixes use SHA-256 digests of presented values, retaining the dictionary's logical `sso-state:{state}` and `sso-ticket:{ticket}` namespaces; this is a physical key-format refinement to document with implementation.

| Record | Contents and lifetime |
|---|---|
| `sso-state:{stateDigest}` | Browser-binding digest, PKCE verifier, nonce, fixed redirect URI, creation time; TTL 600 seconds from start. |
| `sso-ticket:{ticketDigest}` | Browser-binding digest, verified Google `sub`, email and verified-email result, optional display name, purpose LOGIN/REGISTER, creation time; TTL 600 seconds from ticket creation. No Google tokens. |
| `__Host-rs-sso` cookie (proposed) | Random browser binding; HttpOnly, Secure, SameSite=Lax, Path=/, no Domain. Max-Age 600 seconds at start, renewed when callback issues a ticket. It is not the refresh cookie. |

Create each record with a fixed expiry. Use the same conditional Redis script for **state and tickets**. Validate existence, key namespace, browser-binding digest and the expected ticket purpose where applicable. Only on a match delete and return the record in the same atomic operation. A read-only validation never extends the TTL. Wrong-browser/purpose requests must not delete another user's valid record. Do not use separate GET and DEL, which allows concurrent consumers. GETDEL is atomic deletion but does not itself perform the conditional binding check [E4]. No in-process map or Cache Redis fallback.

HTTPS is required in deployment. An explicitly dev-only localhost cookie can use a different name without Secure for HTTP testing, as described in #40. Do not mix `localhost` and `127.0.0.1` during a flow.

## 4. End-to-end flow

### A. Start sign-in

1. Edward's UI performs a top-level navigation to the configured API origin/path for `GET /auth/sso/google`; this is not a fetch expecting JSON.
2. Backend creates the binding cookie, state, nonce and PKCE verifier. Store state only if Auth Redis succeeds; otherwise show controlled unavailability and do not redirect to Google.
3. Redirect to Google's configured authorization endpoint with client ID, exact callback URI, `response_type=code`, `scope=openid email profile`, state, nonce, `code_challenge_method=S256` and the SHA-256 challenge. The verifier stays server-side [E6].
4. No offline access, Google refresh token or Drive/Calendar scopes are needed. No arbitrary `returnUrl`, redirect URI or provider URL may come from the request. Initial success destination is the fixed CP home page; protected-route return support needs a validated relative route design separately.

### B. Callback and identity validation

1. Require the expected state and binding cookie. Run the conditional consume in §3 before the code exchange, including on provider cancellation or error. A wrong browser must leave the real flow usable. Missing, expired, mismatched or replayed state fails safely. Never reflect provider error text.
2. Exchange the code server-to-server using the saved redirect URI, client credentials and PKCE verifier. Use HTTPS, bounded connect/read timeouts and response-size limits. Do not blindly retry an ambiguous code exchange: the provider may already have consumed the code.
3. Validate Google's ID token with trusted discovery/JWKS and a maintained OIDC validator: signature and allowed algorithm, documented Google issuer, audience matching this environment's client ID, expiration, sensible issuance time, and the saved nonce. Check authorized-party (`azp`) rules when applicable. Reject missing/invalid subject. Do not use the unverified email payload or Google's token as a CP bearer. Key retrieval failure must not disable signature verification [E1, E5].
4. Policy accepted by Tai: require an email claim and `email_verified=true` for new SSO registration, without applying CP's restrictive local-email regex or sending a CP activation email. This is a provider-claim check, not local email validation. A verified email still does not authorize linking to an existing account.
5. Find `sso_identity` by `(GOOGLE, sub)`. An existing identity gives LOGIN. For a new identity with verified email, check for a conflicting account. Return `SSO_ACCOUNT_CONFLICT` while a conflicting row exists, including a pending registration awaiting safe cleanup (§5). Otherwise issue REGISTER. Recheck at exchange because account state can change.
6. Create a bound ticket, renew the binding cookie for 600 seconds and redirect only to the configured frontend result route. A failure to store the ticket produces no usable login. Discard Google access/ID tokens after extracting the required verified claims; do not persist provider credentials for this login-only feature.

Google `sub` is the identity key; email can change. Existing identity must never be reassigned because an email changes. Proposed initial policy: keep stored contact email until a separate verified profile-change flow is designed; do not silently overwrite `account.email_normalized` on login [E1].

### C. Frontend result and existing account

Snapshot the query in memory and immediately remove the entire query with `history.replaceState` before branching, including errors and malformed links. Validate the exact parameter set in §1 before exchange. Discard invalid input and render the result page without third-party scripts or analytics. Both result responses/pages should use `Cache-Control: no-store` and `Referrer-Policy: no-referrer`; reverse-proxy/application logs must redact callback and ticket query parameters. The existing query-ticket format still has exposure risk before cleanup; browser binding and short TTL reduce that risk rather than eliminate it.

On the SSO result route, capture/remove the ticket **before normal page-load session restoration**, and let one Auth coordinator own the flow. Never run startup refresh and ticket exchange concurrently. Serialize CSRF bootstrap, any explicit existing-session restoration/logout, ticket exchange and post-auth CSRF bootstrap through #40's session-operation queue. If an existing CP family is restored, pause automatic exchange until the user explicitly confirms the account switch and logout completes; neither the ticket nor `next` authorizes silently replacing it.

For LOGIN, bootstrap CSRF and POST `{ticket}` once to `/auth/sso/session` using #40's browser Origin/CSRF policy. The browser-supplied `next` is only a display hint; the server validates the stored purpose. Backend consumes the ticket, loads and locks the account, verifies ACTIVE status, GOOGLE identity match and `auth_method=SSO`, then creates a refresh family and JWE in one database transaction. Issue credentials only after commit. No conversion of a local account and no elevation to ADMIN from Google claims.

The session JWE contains CP `sub`, role, session ID and auth version plus verified `provider=GOOGLE` and `provider_subject`, as specified in #40. Refresh/logout use the common session machinery. CP logout does not log the customer out of their Google account.

### D. New account registration

For REGISTER, keep the ticket in memory while collecting phone calling code/number, country of residence and birthday. `openid email profile` does not reliably supply these CP registration fields, so prompt all three for the initial flow. Use `/countries` for the country selector; it is not the phone calling-code list. Do not derive country of residence from Google locale.

POST the existing shape:

```json
{
  "ticket": "opaque-one-time-value",
  "phone": { "callingCode": "+84", "number": "912345678" },
  "countryOfResidence": "VN",
  "birthday": "2001-04-06"
}
```

Validate request shape and required fields before ticket consumption where possible. Apply CP phone rules and country FK checks; parse the birthday as a date without adding an age restriction. Email/provider identity come exclusively from the verified ticket, never registration JSON. No local-email regex, password, role, `accountId` or Premium status is accepted from this request.

First validate the live REGISTER ticket, its purpose and browser binding without consuming it. Only then check normalized phone uniqueness, with rate limits on these preflight checks. If already taken, recheck that the bound ticket is still live and return `409 DUPLICATE_PHONE` with `details: [{"field":"phone","issue":"already_registered"}]`. The user may correct the form and explicitly resubmit before the original expiry. Never extend the ticket. Repeat the full binding, purpose and expiry checks in the atomic consume immediately before the database write.

After conditional atomic ticket consumption, one PostgreSQL transaction:

1. Rechecks provider-subject and email/phone uniqueness.
2. Inserts `account`: `auth_method=SSO`, `password_hash=NULL`, `role=CUSTOMER`, `status=ACTIVE`, `activated_at=now`, `auth_version=1`; stores normalized verified email and validated phone fields.
3. Inserts `customer` with `customer_id=account.account_id`, residence and birthday.
4. Inserts `sso_identity` with `provider=GOOGLE`, verified `provider_subject`, `email_at_link`, and account FK.
5. Creates the CP refresh family through #40's shared session logic.

Commit all rows or none; database unique constraints decide races, not a preflight SELECT alone. Return 201 only after commit. No `activation_token` is created for SSO. Google display name remains optional transient display information because the current account/customer schema has no name column; this card does not invent one.

## 5. Collisions, failures and one-time semantics

Use the contract `{code, message, details}` shape for JSON responses. Callback failures use the fixed result-page redirect without credentials. Proposed additions below need contract review.

**Expired local registration proposal for Tai’s review.** Expiry of one activation link cannot by itself release an email. Keep the unique email and phone constraints. A bounded Account cleanup job may retire only a LOCAL CUSTOMER with `activated_at IS NULL` still in `PENDING_ACTIVATION` with at least one issued link, all links expired and none consumed. Under the same account-row lock as activation and future reissue, recheck these conditions using database time. Skip rows with an identity, sessions or unrelated business records. Remove only the obsolete token rows, pending customer and account in one transaction. The lock winner rechecks validity before writing. A committed activation, a newer live link, a constraint failure or a changed status prevents cleanup. A failed attempt with an expired link does not reserve the email. Never cascade into business history. Until cleanup commits, return the existing conflict. A fresh registration afterward gets a new ID and no inherited password, profile or privileges. An old link remains invalid. No cleanup runs at the callback, and no account is converted or linked. This requires explicit team agreement before implementation.

| Case | Response/recovery |
|---|---|
| Cancel, invalid code/state/nonce/token | Callback redirects with existing `SSO_FAILED`; UI offers restart, without provider internals. |
| Missing/expired/used ticket or binding mismatch | Existing `401 SSO_TICKET_INVALID`; restart Google flow. |
| Wrong exchange endpoint for ticket purpose | Proposed 401 `SSO_TICKET_INVALID`; do not consume on purpose mismatch. Never trust `next` to change purpose. |
| Existing identity found during registration race | Existing `409 SSO_ALREADY_REGISTERED`; consumed ticket cannot be used again. Fresh Google flow yields LOGIN. |
| Identity disappeared before session exchange | Existing `404 SSO_NOT_REGISTERED`; restart, never register silently. |
| Disabled/non-SSO account at session exchange | Proposed `403 SSO_ACCOUNT_UNAVAILABLE`; no session. Local password lockout is not a Google password counter. |
| Google email belongs to another CP account | Callback redirects with `?error=SSO_ACCOUNT_CONFLICT` and no ticket. Registration returns `409 SSO_ACCOUNT_CONFLICT` if detected later. Offer the existing sign-in method or a fresh flow after a pending registration is retired. Never expose account details. |
| Phone collision | Both paths return `409 DUPLICATE_PHONE`. Only `phone/already_registered` from preflight permits correcting the form. Any collision after consumption, at the SQL recheck or the unique constraint, returns `phone/restart_sso` in `details` and requires a new flow. If the hint is missing or the result is ambiguous, restart. |
| Invalid field shape | Reserve `400 VALIDATION_FAILED` for corrections before consumption, within the original TTL. If a reference becomes invalid after consumption, roll back and return `401 SSO_TICKET_INVALID` to require a fresh flow. |
| Redis/DB/provider unavailable | No credentials issued; JSON 503 where applicable. Callback uses proposed `SSO_UNAVAILABLE` so UI distinguishes outage from denial; requires contract update. |

Redis consumption and PostgreSQL commit are not one distributed transaction. After consumption, any DB rollback/crash burns the ticket; restart is intentional. If DB commit succeeds but the response is lost, registration may already exist: a fresh Google flow discovers it and uses LOGIN. Do not retry the same ticket, delete the account, or claim exactly-once delivery. An unreachable refresh-family credential can expire normally; the session is not usable without its issued secrets.

If Auth Redis loses transient records, pending flows fail closed and restart. Persisted SSO identities remain in PostgreSQL. Rate-limit flow starts and ticket exchanges to bound memory/abuse; no cache fallback or acceptance of a token merely because Redis is unavailable.

## 6. Frontend handoff to Edward

Current inspected `SsoResultPage.jsx` is a placeholder, and `authService.js` exposes only local login/logout. These are required additions, not claimed existing behavior:

- A Google sign-in button, result/loading/error page and missing-profile form, with UI → hook → service separation.
- Service calls for SSO session and registration. Auth hook alone writes shared Auth state; tokens never go into page props, persistent storage or error telemetry.
- CSRF bootstrap, cookie credentials and session initialization matching #40: bootstrap issues a readable CSRF cookie; the FE copies its plain value into `X-XSRF-TOKEN` for Spring's SPA handler, then bootstraps again after session creation. The refresh credential remains HttpOnly. Current contract returns refresh token in JSON; #40 removes that field and sets the refresh cookie after coordinated approval. Do not implement both modes accidentally or confuse a masked server request token with the plain header token.
- Coalesce duplicate clicks and React StrictMode effects in one in-flight exchange per ticket, outside remount-sensitive state. Permit a new explicit submission only after a correctable pre-consumption response. Clear consumed or uncertain tickets. The interceptor never refreshes or replays an SSO exchange.
- A reload after URL cleanup loses the pending ticket: display “Start Google sign-in again.” Do not store it in localStorage/sessionStorage to hide that limitation. A completed session instead uses #40's normal refresh bootstrap.
- Keep the form usable on validation failures and show expired-ticket recovery clearly. Preserve only non-sensitive form state in memory; clear after success/cancel.
- If a CP user is already signed in, require an explicit account-switch action and complete CP logout before starting Google sign-in. Use #40's single-tab session-operation queue and generation checks, including cookie writes; a generation guard is not cross-tab coordination. Do not let a background callback silently replace the active account. Multiple active tabs/SSO flows are outside initial support.

## 7. Google sandbox and configuration plan

Current scope is checklist only. For a later setup, Minh would create the client and add Tai as an owner after confirmation. Tai supplies the intended Google identity and confirms the team-controlled project/origins, and Edward confirms browser proxy/result paths. These inputs and appropriate account access are required before project/IAM changes. No project, client secret or owner grant has been created by this document; record actual setup evidence only when performed. Never post a client secret in a PR, chat log or screenshot; deliver through the team's private secret channel to ignored env/deployment secrets.

1. Use a team-controlled Google Cloud project and a Web application OAuth client. Configure branding/audience and any test-user list required by the selected testing setup; test with intended demo accounts before presentation. Do not assume every university-managed Google account permits the flow.
2. Register exact externally visible callback URLs, including scheme, host, port and `/api` if the browser proxy uses it. Example only: `http://localhost:5173/api/auth/sso/google/callback` for a Vite proxy, and `https://<team-host>/api/auth/sso/google/callback` for deployment. Backend handler remains `/auth/sso/google/callback`. Do not register the frontend result page as the Google callback.
3. Use separate dev/deployment client credentials where practical. No wildcard callback, user-supplied callback or URL reconstructed from untrusted Host/forwarded headers. Any trusted proxy handling must be explicitly configured.
4. Propose server variables `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REDIRECT_URI`, `CP_FRONTEND_ORIGIN`; keep only blank/example values in `.env.example`. Set secrets through local ignored env or deployment secrets. Never `VITE_`-prefix the client secret; never include it in frontend bundles, screenshots, fixtures or logs.
5. Keep endpoints/discovery configured for Google, not from a request. Request only `openid email profile`; no Google offline-access storage. Rotate a leaked client secret and restart affected pending flows.
6. Run a manual sandbox smoke test for a new account, returning account, cancellation and disallowed/misconfigured redirect, recording redacted outcomes. Unit/integration tests use controlled OIDC/JWKS fixtures and do not depend on Google being online.

Google's web-server documentation explains client registration and exact redirect matching [E2]. These example domains/configuration names are proposals, not deployed addresses or credentials.

## 8. Verification plan and review gate

| Test area | Required evidence |
|---|---|
| Happy paths | New Google account creates exactly one account/customer/identity plus session; returning account creates no duplicate profile. |
| State/browser binding | A wrong-browser callback cannot consume valid state. The original browser still succeeds once. Reject reused or expired state and check cancellation too. |
| Protocol checks | Wrong verifier/nonce/signature/issuer/audience/authorized party and expired token rejected; Google token cannot access CP APIs. |
| Ticket concurrency | Two simultaneous exchanges yield at most one consumer; purpose/binding mismatch cannot destroy a valid ticket; TTL is not extended by reads. |
| Profile constraints | Required phone/country/birthday prompted; invalid phone/country rejected; no invented age rule or local-email regex; SSO password login denied. |
| Account collisions | Correct a duplicate phone before consume without extending the TTL. A DB race burns the ticket and leaves no partial rows. Verify each callback error and the absence of a ticket on failure. |
| Pending cleanup proposal | Exercise simultaneous activation, a newer link, an active account and a disabled account. Only an eligible, fully expired pending registration is released. Its old link cannot activate a replacement account. |
| Session parity | CP JWE includes provider-derived identity and CP ID/role; refresh/logout follow #40, including family revocation. |
| Failure boundaries | Redis loss, code-exchange timeout, DB rollback and lost post-commit response lead to safe restart; no automatic ticket replay. |
| Frontend | StrictMode/double-click exchanges once; startup refresh cannot race exchange/cookie writes or replace another account; pre-consumption validation permits correction within the original TTL; query cleaned; reload/cancel/restart clear; no token leak in logs, referrers or browser storage. |
| Environment | Callback matches external proxy route exactly; secret absent from Git and bundle; real sandbox smoke test recorded separately. |

Tests above are planned, not executed. #41 can proceed as documentation before #26 is merged, but runtime work depends on skeleton, Auth Redis/core DB, agreed #40 transport and Google sandbox configuration. No PP contract change is needed for this internal flow.

Review actions: Tai checks binding, validation, DB constraints and failure semantics. Edward checks exchange/form UX and #40 compatibility. Record actual feedback; synchronize accepted codes (`SSO_ACCOUNT_UNAVAILABLE`, `SSO_ACCOUNT_CONFLICT`, `SSO_UNAVAILABLE`) and **both** consumed-ticket restart cases (`409 SSO_ALREADY_REGISTERED`, `404 SSO_NOT_REGISTERED`) in one contract PR with #49/#58. Neither error permits reusing the ticket on the other exchange endpoint. Merge to `dev`, then Review → Staging → Deployment → Done, recording Deployment N/A for this document-only task. Approval of a design is not sandbox/runtime completion.

## 9. Sources and traceability

RoomScanner baseline rechecked against `origin/dev` at `10f89a7` on 13 December 2026, Tai's review at `aac3de9`, and the #49 revision `a8d6ff5`. SSO endpoints still have the older JSON refresh response until the coordinated contract PR is approved.

- [CP SRS v1.2](../../milestone%20requirement/CustomerPortalSRS_v1.2.md), §2.1.3 and §2.2.3.
- [Internal API contract](../../api-contract/Team12_API_Contract_Internal.md), §1 Google flow/register and §2 SSO session.
- [Data dictionary](../../diagram/m2_diagram/ERD%20docs/CP-data-dictionary.md), §4 account/customer/sso_identity/refresh_token and Auth Redis.
- [Backend container](../../diagram/m1_diagram/BE%20docs/CP-backend-container.md), Account → Google and Security → Auth Redis.
- [Draft #40](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/blob/docs/40-security-plan/docs/security/40-security-plan.md), especially browser-session proposal and revocation semantics; not an approved contract.
- Frontend reference: current `dev` snapshot, `frontend/src/pages/SsoResultPage.jsx`, Auth services and shared auth/HTTP files. The skeleton is merged; cookie/SSO integration is not implemented by this plan.

Primary external references consulted 11 December 2026:

- [E1 — Google OpenID Connect](https://developers.google.com/identity/openid-connect/openid-connect): server flow, ID-token verification and subject identity.
- [E2 — Google OAuth web-server applications](https://developers.google.com/identity/protocols/oauth2/web-server): client setup and redirect configuration.
- [E3 — Spring Security OAuth2 Login advanced configuration](https://docs.spring.io/spring-security/reference/servlet/oauth2/login/advanced.html): customizing protocol endpoints and handlers.
- [E4 — Redis GETDEL](https://redis.io/docs/latest/commands/getdel/): atomic consume primitive and its limits for conditional binding.
- [E5 — OpenID Connect Core §3.1.3.7](https://openid.net/specs/openid-connect-core-1_0.html#IDTokenValidation): ID-token claim validation.
- [E6 — RFC 7636](https://www.rfc-editor.org/rfc/rfc7636.html): PKCE verifier/challenge.

The detailed binding, ticket-failure and profile policies are proposed CP decisions, not claims that a library supplies them automatically. RentXE was not accessed or modified for this task; its previous auth reference does not establish a Google SSO implementation to copy.
