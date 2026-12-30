# Google sign-in integration (#128)

Use the [#41 design](../plans/security/41-google-sso-plan.md) and [internal contract](../api-contract/Team12_API_Contract_Internal.md). The `google` Spring profile enables the provider exchange. Without it, the browser returns to SSO_UNAVAILABLE and both ticket endpoints return 503 after the browser security checks. The team has a Google web client for testing: a real sign-up, returning sign-ins and logout passed on local Docker on 28 Dec ([evidence](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/128#issuecomment-8156962837)). The HTTPS callback of a deployed address still needs team confirmation.

## Verify locally without Google

Run `./mvnw "-Dtest=Google*Test,AuthFlowTest" test` in backend with JDK 25 and Docker, or use `mvnw.cmd` on Windows. GoogleFlowTest substitutes the provider exchange and disables real mail delivery. PostgreSQL and Auth Redis run in disposable containers. GoogleTokensTest uses locally signed test tokens and [the RFC 7636 PKCE example](https://www.rfc-editor.org/rfc/rfc7636#appendix-B). No test contacts Google.

With activation resend enabled, a guest requesting a link for a Google customer gets the same empty 202 as for an unknown address. The request creates neither an activation token nor an email job. Only a pending local registration can receive a local link. When delivery is disabled, resend returns 503 before looking up the address. These cases are independent of the Google profile.

## With the team's Google web client

The callback distinguishes a signed-out browser from an uncertain session. A refresh 401 allows the ordinary guest flow. A retryable dependency error or source limit keeps the unused ticket in memory for a manual retry, subject to Retry-After and ticket expiry. A lost response, REFRESH_OUTCOME_UNKNOWN or another unclassified 503 ends automatic recovery. The result page asks for a fresh Google sign-in, sends no ticket exchange and hides the registration form. The backend still makes the final decision about a live session.

For a deliberate restart after an unknown outcome, store a single flag in sessionStorage on the tab. The next Google return consumes it and skips automatic refresh. An intervening ordinary page discards the flag. No ticket, identity or token goes into storage. The exchange bootstraps CSRF and the backend still checks for a live session. The start endpoint never clears another tab's refresh cookie. If site storage is disabled, the restart button reports the problem. This does not coordinate simultaneous sign-ins across tabs.

To check those branches locally, run `npm test -- src/modules/auth/ui/accountPages.test.jsx` in frontend and `./mvnw -Dtest=GoogleFlowTest test` in backend. The mock refresh endpoint can fail before the page loads. No Google credentials are needed for these tests.

- Agree the application origin and web client with Tài. Configure the exact callback `<CP_BROWSER_ORIGIN>/api/auth/sso/google/callback`. Use HTTPS except the local loopback dev origin. For a test on your own computer, register `http://localhost:5173/api/auth/sso/google/callback`. The proxy strips /api. Keep query strings, credentials and HTTP wire logs off at the edge, application and analytics.
- Supply CP_GOOGLE_CLIENT_ID and CP_GOOGLE_CLIENT_SECRET only to backend via ignored `infra/.env` or the deployment secret store. For the [full stack](full-stack.md), append `-f compose.google.yml` after `-f compose.full.yml` before the command. For a minimal stack, append it after `-f docker-compose.yml`. The overlay includes `google` without replacing the active profiles. Do not enable dev identity. Never share expanded Compose output.
- Start from the signed-out UI with a top-level navigation to `/api/auth/sso/google`. The backend uses the [Google authorization code flow](https://developers.google.com/identity/openid-connect/openid-connect), fixed Google key endpoint, Nimbus RS256 JWT processor and claim checks, PKCE S256, nonce and a short-lived HttpOnly browser binding. A single audience is supported. No Google tokens are stored. Changing a verified email never changes identity ownership.
- On `/auth/sso/result` capture the one-time ticket and LOGIN or REGISTER in memory, immediately remove the entire query, reject duplicate or mixed results and bootstrap CSRF before exchanging. The shared browser entry captures the query before router creation and restoration. The result screen waits for restoration, asks before switching an active session and stops on a restore failure. A signed-in user starting from the account pages must confirm sign-out before leaving CP. An expired or disabled owner's cookie cannot block a new flow. Serialize exchange, refresh, sign-out and account switching. Use the new CSRF bootstrap after login. Never automatically replay an ambiguous exchange. A fresh Google flow discovers a committed account.
- The default source limits separate Google start from exchange and from local sign-in. A quota-store outage returns SSO_UNAVAILABLE. A 429 leaves the ticket unspent. The browser never automatically resubmits an SSO POST, even on a CSRF rejection.
- The exact callback location suppresses nginx error output because upstream failures can include credential-bearing request URLs. Inspect upstream availability via health checks. Never paste raw callbacks into issue comments.
- Exercise new registration, existing login, consent refusal, phone correction, email conflict, disabled account, expiry, logout and refresh. Verify HTTPS cookie attributes, query removal, response headers and logs using redacted evidence. No live provider, frontend or deployment evidence is claimed.

### Session recovery on a Google return

If the initial refresh result is unknown, stop both LOGIN and REGISTER. A fresh Google start checks
the existing session on the server. A one-use marker in this tab skips automatic refresh on the return,
even after cancellation. The marker stores only `1`. If the tab cannot store it, show recovery guidance.

The original refresh may never have reached CP. A live cookie then blocks Google start with the same
`SSO_ACCOUNT_CONFLICT` as an email collision. On restart, **Open RoomScanner** opens the home page
with its normal session check only when selected. The customer can then sign out to change accounts.
**Sign in** still offers password login. The callback itself neither retries refresh nor clears cookies.

### Differences from the original plan

The application uses the existing CP_BROWSER_ORIGIN and derives the exact /api callback from that one trusted setting. This avoids a second, inconsistent origin. CP_GOOGLE_CLIENT_ID and CP_GOOGLE_CLIENT_SECRET follow the backend naming convention. Nimbus verifies Google signatures and required JWT claims. The adapter adds Google issuer, single-client audience, time and nonce policy. The JDK client performs the bounded HTTPS exchange. Using the existing Nimbus dependency preserves the existing ticket and session lifecycle. It leaves protocol glue and provider configuration to maintain here.

## Account maintenance

Daily pending-local cleanup is separately opt-in via `cp.google.cleanup-enabled=true` and is off in the overlay. Keep it off until the merged data model and job ownership are reviewed. It runs at 02:30 Vietnam time in ascending key batches of 100, locks each account, rechecks expiry and related records, and uses a separate transaction per candidate. Nonrestrictive incoming delete rules disable selection. Restrictive business references roll back that candidate. Cross-store references require a separate review before activation. The callback never retires accounts.

Prepared with AI assistance for teammate review.
