# Account security (#82)

The account controller delegates to `AuthInternalApi`. Use the dev fixture only for isolated
loopback work. The default Compose profile uses real authentication. `AccountApi.emailOf`
returns active customer addresses in that profile. The #71 fixture stays restricted to its dev condition.

## Local setup

1. Follow the [Docker guide](docker-guide.md). Rebuild after changing branches. Open
   `http://localhost:5173` (or the value of FRONTEND_PORT). Use that exact origin for writes.
   The nginx container replaces forwarded source headers. Only its resolved address is trusted.
2. For HTTP loopback development the refresh cookie is `rs-refresh-dev`. The two random 32-byte
   local keys live in the private `account-keys` volume. Host Java uses `~/.roomscanner/keys`
   unless CP_LOCAL_KEY_DIR is set. Use the same keys for services sharing the same data.
   A volume reset loses those keys. Never delete the passport key while keeping encrypted data.
3. For HTTPS set CP_BROWSER_ORIGIN to the exact external origin without a trailing slash and inject
   distinct Base64-encoded 32-byte CP_ACCESS_KEY and CP_PASSPORT_KEY from outside Git. Back up keys
   separately. HTTPS uses the `__Host-rs-refresh` cookie with Secure, HttpOnly, SameSite=Lax and Path=/.
   Do not use the loopback defaults in deployment.
4. The UI integration is #87. To test the API independently use the same browser origin and /api prefix.
   Start with GET /auth/csrf, preserve cookies and copy XSRF-TOKEN to X-XSRF-TOKEN on every write.
   Use a valid country in the core database. Follow the [registration contract](../api-contract/Team12_API_Contract_Internal.md#ep-register).
   Activation is a one-use 24-hour GET after explicit confirmation. Registration commits before calling
   EmailSender with ACCOUNT_ACTIVATION and activationUrl. #74 only logs the template name. Real delivery
   needs #88. A delivery error after commit leaves the pending identity reserved.
5. After login bootstrap CSRF again. Pass the returned access token as Bearer. Refresh has an empty
   body and rotates the cookie. Logout requires the bearer, Origin and CSRF. Bootstrap again afterwards.
   A 503 REFRESH_OUTCOME_UNKNOWN requires a fresh sign-in. Never retry a lost rotation blindly.

For a new local account use an unused address such as `liv_parker@example.org` and a fresh phone
number. CP-REG-M02 permits letters, digits, hyphens and underscores before the @. The address
`liv.parker@example.com` belongs to the A1 seed in #32. It works as an existing login identifier
but does not meet the local registration rule.

On refresh, only a 503 with `AUTH_DEPENDENCY_UNAVAILABLE` permits a manual retry in the same
session. This response is reserved for an operation that failed inside the transaction and rolled
back. A database exception during commit may mean the old cookie was already spent. Treat that
case, a timeout or a lost response as uncertain and sign in again. Replaying a spent cookie
revokes the whole session family.

## Verification and handoff

Run `./mvnw -B clean verify` in backend with JDK 25 and Docker. AuthFlowTest captures a synthetic
email with a mock sender and tests HTTP security through Spring's filter chain with PostgreSQL and Redis.
Passwords use Argon2id (19 MiB, two iterations, parallelism 1) without an encoder prefix.
Use the same PasswordEncoder for #30. JWE uses direct authenticated encryption via Nimbus.
The active key ID is cp-1. Coordinated key rollover, real Mailtrap, SSO, WebSocket and separate
service authorization for the partner and Stripe endpoints remain integration work. Those endpoints
are denied until their owners provide the respective checks. CSRF, user roles and account identity
do not replace resource ownership checks in the business modules.

See [the security plan](../security/40-security-plan.md) for the session model,
[Spring CSRF support](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html),
[OWASP password storage](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html)
and [refresh replay protection](https://www.rfc-editor.org/rfc/rfc9700.html#section-4.14.2).
