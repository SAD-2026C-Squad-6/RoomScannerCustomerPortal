# Account security (#82)

The account controller delegates to `AuthInternalApi`. Use the dev fixture only for isolated
loopback work. Never put the fixture behind a proxy, even on the same host. Proxied callers can
all appear local. Keep CP_DEV_CUSTOMER_ENABLED=false when testing via a proxy. The default
Compose profile uses real authentication. In every profile, AccountApi.emailOf reads active
customer addresses from PostgreSQL. No customer means no address. A database failure reaches
the notification worker so it can retry. DevCustomerLookup alone is restricted to A1.

## Local setup

1. Follow the [Docker guide](docker-guide.md). Rebuild after changing branches. Open
   `http://localhost:5173` (or the value of FRONTEND_PORT). Use that exact origin for writes.
   The nginx container replaces forwarded source headers. Only its resolved address is trusted.
2. For HTTP loopback development the refresh cookie is `rs-refresh-dev`. The three random 32-byte
   local keys live in the private `account-keys` volume. Host Java uses `~/.roomscanner/keys`
   unless CP_LOCAL_KEY_DIR is set. Keep this directory private. Local generation needs a filesystem
   supporting hard links and owner-only permissions (POSIX 0600 or a Windows owner ACL). A complete
   file is published without overwriting a concurrent start. On other filesystems supply all three keys.
   Use the same keys for services sharing the same data.
   A volume reset loses those keys. Never delete the passport key while keeping encrypted data.
3. For HTTPS set CP_BROWSER_ORIGIN to the exact external origin without a trailing slash and inject
   distinct Base64-encoded 32-byte CP_ACCESS_KEY and CP_PASSPORT_KEY from outside Git. When enabling resend,
   also inject an independent CP_ACTIVATION_KEY of the same length on every replica. Back up keys
   separately. HTTPS uses the `__Host-rs-refresh` cookie with Secure, HttpOnly, SameSite=Lax and Path=/.
   Do not use the loopback defaults in deployment.
4. The UI integration is #87. To test the API independently use the same browser origin and /api prefix.
   Start with GET /auth/csrf, preserve cookies and copy XSRF-TOKEN to X-XSRF-TOKEN on every write.
   Use a valid country in the core database. Follow the [registration contract](../api-contract/Team12_API_Contract_Internal.md#ep-register).
   Activation is a one-use 24-hour GET after explicit confirmation. Registration commits before calling
   EmailSender with ACCOUNT_ACTIVATION and activationUrl. The #88 SMTP sender delivers the link to the
   configured sandbox. A delivery error after commit leaves the pending identity reserved.
5. After login bootstrap CSRF again. Pass the returned access token as Bearer. Refresh has an empty
   body and rotates the cookie. Logout requires the bearer, Origin and CSRF. Bootstrap again afterwards.
   A 503 REFRESH_OUTCOME_UNKNOWN requires a fresh sign-in. Never retry a lost rotation blindly.

For a new local account use an unused address such as `liv_parker@example.org` and a fresh phone
number. CP-REG-M02 permits letters, digits, hyphens and underscores before the @. The address
`liv.parker@example.com` belongs to the A1 seed in #32. It works as an existing login identifier
but does not meet the local registration rule.

On refresh, only a 503 with `AUTH_DEPENDENCY_UNAVAILABLE` permits a manual retry in the same
session. Admission can fail before the transaction begins, or the transaction can roll back. A database exception during commit may mean the old cookie was already spent. Treat that
case, a timeout or a lost response as uncertain and sign in again. Replaying a spent cookie
revokes the whole session family.

## Source limits for the browser client (#87)

Register, activate, resend, login and refresh each admit 20 calls per trusted source per rolling 60 seconds
in separate Auth Redis windows. This reuses the login staging limit as a starting point. Shared IPs
can exhaust a window, so review the thresholds before deployment. Logout stays available.
Login keeps 429 LOGIN_RATE_LIMITED. Register, activate and resend, plus refresh return **429 AUTH_RATE_LIMITED**
with Retry-After in whole seconds, before account lookup, email, activation or rotation. Keep the
pending action and let the customer retry manually after that delay. Never automatically resend a
refresh or activation. For contract lock 2, include this code alongside REFRESH_OUTCOME_UNKNOWN.

## Resending activation links (Sprint 4, Internal Lock 2 §6)

After the same CSRF bootstrap, POST `/api/auth/activation/resend` with JSON `{"email":"liv.parker@example.com"}`.
The example is an existing seed address. Use a pending local registration to observe actual queueing.
Wait at least one minute from registration or the previous issuance. Never automatically retry this write.
Use the same message for every empty 202 response, for example “If your account is awaiting activation, check
your email.” This acknowledges the request only. Missing or malformed addresses return 400 VALIDATION_FAILED.
A 503 AUTH_DEPENDENCY_UNAVAILABLE before any change allows a later manual retry. A lost acknowledgement
after the work is prepared returns 202 because the transaction might have committed.

Account locks the pending account, checks the cooldown and replaces unused activation rows. Notifications
queues ACCOUNT_ACTIVATION in core_outbox in that same transaction. The key is the activation UUID,
the payload is empty and no inbox row is created. Account stores only the token digest. It uses a separate
HMAC key to reconstruct the same link for a retry, verifies the digest and current pending state, then calls
EmailSender. All replicas need the same persistent CP_ACTIVATION_KEY. Changing it while jobs are outstanding
prevents reconstruction. Drain jobs before rotation. Already delivered links are checked against their hashes.

Activation resend and its worker default to off. Set CP_NOTIFICATIONS_ACTIVATION_ENABLED=true on the backend
only after checking the sandbox sender. Account and Notifications use a dedicated activation timer, separate
from the #88 inbox worker. With resend disabled or required SMTP settings missing, a well-formed request
returns 503 before the account lookup, the previous link stays valid and the worker takes no jobs.
This checks configuration only. Incorrect credentials or a later outage can still delay delivery after a
replacement commits. A 202 cannot guarantee arrival. The private mail worker calls ActivationQueueApi one second after the previous
round, up to ten jobs per round. Slow SMTP does not occupy the scheduler used by Stripe sweeps.
A claim lasts two minutes. Failures retry after 1, 5, 15 and 60 seconds, up to five delivery attempts.
A terminal row has delivered_at set. Check last_error for LINK_INACTIVE or DELIVERY_UNCONFIRMED.
An in-flight email may contain an already superseded link. A lost SMTP acknowledgement can cause duplicate
copies of one link. Only one link can activate the account.

Verify delivery against local SMTP before enabling it elsewhere. Watch for two warnings during setup.

- If activation is enabled but required SMTP settings are missing, the worker warns once at startup and
  leaves queued jobs untouched. Check the sender, host and required login settings, then restart the backend.
- If the fifth attempt fails or the final lease expires, only the worker that closes the row can warn.
  The warning identifies the outbox `message_id`, attempt limit and exception type or `last lease expired`.
  A crash after the database update can prevent the warning. Check `delivered_at` and `last_error` for
  the job's final state, then check the sandbox inbox before requesting another link.

Keep addresses, links, activation IDs, credentials and provider exception messages out of logs.

## Verification and handoff

Run `./mvnw -B clean verify` in backend with JDK 25 and Docker. AuthFlowTest captures a synthetic
email with a mock sender and tests HTTP security through Spring's filter chain with PostgreSQL and Redis.
Passwords use Argon2id (19 MiB, two iterations, parallelism 1) without an encoder prefix.
Use the same PasswordEncoder for #30. JWE uses direct authenticated encryption via Nimbus.
The active key ID is cp-1. Coordinated key rollover, Google sign-in (#128) and WebSocket (#129) remain
open (28 Dec). Every other unknown route is denied. Stripe's webhook is public and checks its signature,
and the partner has no REST route: it only talks over Kafka. CSRF, user roles and account identity
do not replace resource ownership checks in the business modules.

See [the security plan](../plans/security/40-security-plan.md) for the session model,
[Spring CSRF support](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html),
[OWASP password storage](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html)
and [refresh replay protection](https://www.rfc-editor.org/rfc/rfc9700.html#section-4.14.2).
