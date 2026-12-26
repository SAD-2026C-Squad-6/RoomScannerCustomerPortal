# Account and Profile — proposed FE/BE contract addendum

Version 0.1 · 12 December 2026 · Author: Minh, with AI assistance.

**Status: accepted by Tài on 13 December 2026, with changes: the passport is masked (§7) and avatars are JPEG/PNG only in Sprint 3 (§6). Merged into the Internal contract (§1–§3) on 15 December 2026 (PR #59): follow the Internal contract. This file keeps the reasons and the test checklist (§8).** This document resolves the seven questions in Edward's #44 account-pages plan. “Must” below describes the proposed implementation contract, not verified current behaviour. Once accepted, incorporate these changes into Internal §1–3, endpoint examples, #40/#41 plans and FE mocks together. Until then, the main contract remains the published baseline.

Related work: #40 / [security PR #49](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/49), #41 / [SSO PR #50](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/pull/50), and FE #44. Tài reviews BE/security consistency; Edward reviews FE and mock compatibility. Minh owns the Account/Profile behaviour; avatar infrastructure is coordinated with Tài. No message has been sent on Minh's behalf.

## 1. Decisions at a glance

| Edward's question | Proposed contract |
| --- | --- |
| 1. Login errors and countdown | 401 invalid credentials; 403 not activated only after a correct local password; 423 locked with remaining seconds in `Retry-After`. Five failures in 60 seconds trigger a 15-minute lock. |
| 2. Duplicate phone | 409 `DUPLICATE_PHONE` for local registration, SSO registration and profile phone updates. |
| 3. Invalid/expired activation | 400 `ACTIVATION_TOKEN_INVALID` for unknown, malformed, expired or consumed tokens. Lifetime 24 hours; single use. |
| 4. Avatar | JPEG/PNG (WebP later); at most 5,242,880 file bytes (5 MiB); server validates and converts to a 256 × 256 JPEG. |
| 5. Email destination | Configured FE origin + `/activate?token=...`; FE calls the existing backend activation endpoint after explicit confirmation. |
| 6. Header avatar | Read `avatarUrl` from own profile after login/session restoration; FE owns shared state and fallback rendering. |
| 7. Birthday/passport | Add `birthday` and nullable `passportNumberMasked` (last 4 characters only) to own-profile GET and successful PUT responses; both remain read-only through profile PUT. |

The 15-minute lock, upload limits/output, and detailed error codes are team proposals. The 24-hour activation lifetime already appears as a proposal in the data dictionary. None of these numbers is presented as a lecturer-mandated value.

## 2. Common transport and errors

All paths below are **backend paths**. A browser deployment may prefix `/api`, which its proxy removes. Production uses HTTPS. JSON responses use `application/json`; authentication/activation/profile responses use `Cache-Control: no-store`. Private response bodies, passwords, activation tokens and passport values must not enter application logs or analytics.

Error shape is the existing shared type, with `details` always an array in this addendum:

```json
{
  "code": "DUPLICATE_PHONE",
  "message": "This phone number is already registered.",
  "details": [{ "field": "phone", "issue": "already_registered" }]
}
```

FE branches on HTTP status plus `code`, not the English `message`. Map field errors through `details`; messages may be localized. Do not manufacture success for a timeout or treat every 401 as a refresh instruction: login/activation failures do not trigger refresh. Existing customer-token expiry/revocation rules remain in #40.

Bad request shape or required fields: `400 VALIDATION_FAILED`. Expected unavailable account dependencies: `503 AUTH_DEPENDENCY_UNAVAILABLE`; profile/storage availability errors: `503 PROFILE_DEPENDENCY_UNAVAILABLE`. Use a retryable error screen and preserve unsent user input. No SQL, storage or stack-trace text in responses. Unexpected 500/network errors have a generic FE fallback.

This addendum does **not** resolve #40's separate refresh-cookie/CSRF proposal. Success token payloads remain as in the published contract until that decision is accepted. FE must not independently mix cookie and JSON refresh variants. Profile writes use the agreed session protections; bearer authentication and any adopted CSRF/origin controls must not be bypassed by multipart requests.

## 3. Login — `POST /auth/login`

Request and successful response retain the existing schema: `identifier`, nullable `callingCode`, `password`; successful login supplies the agreed access/session fields.

| HTTP / code | Condition | FE behaviour |
| --- | --- | --- |
| 400 `VALIDATION_FAILED` | Missing/invalid request fields; phone identifier without calling code | Field error; no lockout failure counted |
| 401 `INVALID_CREDENTIALS` | Unknown account, wrong password, disabled account, or SSO-only account used for local login | “Email/phone or password is incorrect.” No indication which field/account exists |
| 403 `ACCOUNT_NOT_ACTIVATED` | Correct password for a LOCAL account with `PENDING_ACTIVATION`, provided no lock is active | Ask user to check their activation email; issue no session |
| 423 `ACCOUNT_LOCKED` | The fifth wrong password in the rolling 60-second window, or an active account lock | Read `Retry-After`; show countdown and disable password submit |
| 503 `AUTH_DEPENDENCY_UNAVAILABLE` | Required auth dependency unavailable | Retryable availability message; do not count as wrong password |

Only disclose pending activation after verifying the local password. Locked status is checked first. Password verification for unknown accounts uses a comparable dummy-hash path. A correct pending-activation password neither creates a session nor adds a failure. Successful ACTIVE login clears the failure window through the atomic lock-check/reset described in #40.

**Lock policy:** count wrong local-password attempts by resolved account ID, combining email and phone. At server time `t`, count failures in `(t − 60 seconds, t]`; failure five starts a 900-second lock. Failures one through four return 401. Reject requests while locked without extending the expiry. At expiry, discard the previous lock/failure window. Do not count validation errors, service outages or the correct-password activation response. Retain the #40 account-based counter, concurrency rules and supplementary bounded source throttling. A local-password lock does not revoke existing sessions or disable Google login.

Example response immediately after locking:

```http
HTTP/1.1 423 Locked
Content-Type: application/json
Cache-Control: no-store
Retry-After: 900

{"code":"ACCOUNT_LOCKED","message":"Too many failed attempts. Try again later.","details":[]}
```

`Retry-After` is an integer delta in seconds, `ceil(remaining lock milliseconds / 1000)`, from 1 to 900 while locked. At expiry the backend evaluates the new request normally. FE uses an elapsed-time deadline, updates on tab resume, and enables submit when its countdown reaches zero; the server remains authoritative. Do not hardcode 04:59, reset to 15 minutes on every failed submit, or auto-submit at zero. An absent/malformed header shows a generic locked message without an invented timer. On reload, do not probe login automatically; the next user submission can obtain current server state. If cross-origin development is used, expose `Retry-After` through the exact permitted-origin CORS configuration.

Trade-off: keeping the existing 423 and explicit registration conflicts reveals some account-existence information. This is a deliberate compatibility/usability choice; it is not the fully generic response policy recommended by [OWASP Authentication](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html). The pending-state response is restricted to correct-password callers.

## 4. Phone uniqueness — registration and profile update

Apply `409 DUPLICATE_PHONE` to `POST /auth/register`, `POST /auth/sso/register`, and `PUT /customers/me`. Match the existing dictionary: `callingCode` plus `number` produces the unique `account.phone_e164` identity. `number` is a string of 1–12 ASCII digits, preserving leading zeroes; `callingCode` is a valid supported international calling code. Use exactly the same accepted representation in registration, login, SSO completion and edits. Do not independently strip a national prefix or apply conflicting regional normalization in one endpoint.

This guarantees uniqueness of the exact accepted contract representation, not proof that all regional phone-format aliases identify different real telephone lines. The dictionary field name `phone_e164` alone does not establish canonical E.164 normalization. If the team wants to accept national-prefix/international-format aliases, agree one shared normalization policy and migration before enabling them; do not quietly add endpoint-specific conversion.

The full phone pair must be supplied when editing a phone. Retaining the customer's current phone succeeds. Another account's phone returns the same duplicate response regardless of its activation state. The database unique constraint is authoritative: concurrent registrations/edits cannot both succeed. Map only the known uniqueness violation to 409; roll back the entire account/profile operation. Do not expose the other customer's ID.

Local registration also retains `409 DUPLICATE_EMAIL`, with detail `{field:"email",issue:"already_registered"}`. Validate shape first. If both conflicts are observed, report email first; FE must also handle a subsequent phone conflict. SSO ticket validity/consumption retains #41 semantics: a failed registration must not create a partial account or an accidental local password. A consumed ticket requires restarting Google sign-in, not resubmitting it indefinitely.

## 5. Activation link and endpoint

Email links use a trusted configured frontend origin:

```text
https://<configured-frontend-host>/activate?token=<URL-encoded-opaque-token>
```

Never derive that origin from an arbitrary client-supplied redirect URL or untrusted Host header. The FE activation page must not consume a token during route prefetch or repeated render effects. It presents “Activate account”; one explicit action calls `GET /auth/activate?token=...` through the API layer. Disable duplicate clicks while pending. This preserves the published GET endpoint, but GET performing a mutation remains a design trade-off; do not claim this prevents all email scanners from consuming a direct API link.

| HTTP / code | Meaning |
| --- | --- |
| 200 | `{ "customerId": "<uuid>", "status": "ACTIVE" }` after committed activation |
| 400 `ACTIVATION_TOKEN_INVALID` | Missing/malformed, unknown, expired or consumed token; also an otherwise unusable activation link |
| 503 `AUTH_DEPENDENCY_UNAVAILABLE` | Required dependency unavailable; no success claimed |

Proposed lifetime is **24 hours from creation**: valid only while `now < expires_at` and `consumed_at` is null. Store only its hash. Token consumption and account activation occur in one DB transaction, with concurrent use allowing only one success. Successful activation consumes outstanding activation tokens for the account; subsequent attempts return the same invalid-link error. Never reactivate a DISABLED account. On success show “Account activated” with a link to `/login`; no automatic session is issued.

For invalid/expired/used links, show “This activation link is invalid, expired, or already used. If you have already activated your account, sign in.” No public resend endpoint currently exists: do not show a working “Resend” action or invent that API. An expired unactivated account needs a separately agreed recovery/resend task before a complete recovery flow can be claimed.

The page uses `Referrer-Policy: no-referrer`, no third-party scripts/assets, and redacts token query strings from access/error logs. Remove the query from browser history after the terminal result; do not persist the token in browser storage. For an uncertain network result, do not assert activation failed or automatically replay indefinitely: explain that it may have completed and allow sign-in/checking the original link. Used-token rejection is not evidence that the account remains inactive.

## 6. Avatar — `POST /customers/me/avatar`

Requires a valid CUSTOMER session and uses only that principal's customer ID. Multipart form has exactly one `file` part and no customerId/object-key override. FE sends a native `FormData`; its HTTP adapter must bypass JSON serialization and allow the browser to generate the multipart boundary. Do not globally alter JSON request handling.

| Property | Proposed value |
| --- | --- |
| Input format | JPEG (`image/jpeg`), PNG (`image/png`). Static WebP (`image/webp`) is **later**, not Sprint 3: it needs an extra Java image library. |
| Maximum file bytes | **5,242,880**, inclusive: 5 MiB; reject 5,242,881 bytes |
| FE label | “JPEG or PNG, up to 5 MiB” |
| Input dimensions | Positive width/height; neither over 8,192 pixels; total pixels at most 16,000,000 |
| Animation | Reject animated PNG and all GIF/SVG/WebP uploads |
| Stored output | Apply orientation; centre-crop to square; resize to **256 × 256**; flatten transparency on white; encode JPEG at quality 0.85; strip metadata |
| Output limit | At most 262,144 bytes (256 KiB); reject with `422 INVALID_IMAGE` if processing cannot produce compliant output |

These numeric/image choices are team standards proposed to satisfy CP-PROFILE-M01, not official SRS constants. Small input images may be upscaled to the fixed output size. FE can show a circle using CSS; the stored image remains square.

File extension/MIME alone are insufficient. BE must inspect the signature and decode using a bounded, maintained image library; enforce dimensions before allocating full pixel buffers where possible, limit processing resources and re-encode the result. WebP is not accepted in Sprint 3 (`415 UNSUPPORTED_FILE_TYPE`). If it is added later, WebP decoding and animation detection must be demonstrated with the selected Java 25 library before advertising support. [OWASP File Upload](https://cheatsheetseries.owasp.org/cheatsheets/File_Upload_Cheat_Sheet.html) supports these layered controls; the exact values above are our proposal.

| HTTP / code | Condition |
| --- | --- |
| 400 `VALIDATION_FAILED` | Missing/empty file, multiple file parts, wrong multipart shape or unexpected fields |
| 413 `FILE_TOO_LARGE` | File exceeds 5,242,880 bytes, or total request exceeds the bounded request cap |
| 415 `UNSUPPORTED_FILE_TYPE` | Unsupported format; supplied MIME/extension conflicts with detected format |
| 422 `INVALID_IMAGE` | Supported-format image is corrupt, animated, exceeds dimension/pixel limits, or cannot meet output rules |
| 503 `PROFILE_DEPENDENCY_UNAVAILABLE` | Storage/database/processing infrastructure temporarily unavailable |
| 200 | `{ "avatarUrl": "<browser-loadable-url>" }` after object upload and profile-pointer commit |

Accept absent/generic `application/octet-stream` part MIME only when signature and decoding confirm an allowed format. FE's allowed-type check is usability assistance; backend verification is authoritative. Enforce size while streaming and before expensive processing. Set a total multipart request cap of 6,291,456 bytes (6 MiB), with the same or larger ingress limit and structured 413 handling. FE still handles a non-JSON ingress error generically. For overlapping failures, authentication/ingress limits can reject first; within the upload handler validate shape, file size, format and decoded properties in that order.

Current team infrastructure is **RustFS**, an S3-compatible store, per the 12 December team note. Use configured storage endpoints (Docker uses a resolvable service address, not assumed localhost). Store only `customer.avatar_object_key` in SQL. Use generated immutable object keys, never the upload filename. Keep the bucket private and return a browser-reachable signed GET URL valid for 15 minutes; the browser must not receive object-store credentials or internal Docker addresses. Signed URLs are temporary capabilities; do not log them.

Upload the new processed object before changing the DB pointer. Commit the pointer before returning 200; keep the old pointer on failure. Best-effort cleanup of unreferenced uploads/old objects must not delete the currently referenced object during concurrent updates. An unsuccessful cleanup does not undo a committed successful avatar update. No cross-storage atomicity is claimed. On an ambiguous timeout, GET the profile to reconcile before telling the user to re-upload.

## 7. Own profile and header state

`GET /customers/me` returns only the authenticated CUSTOMER's profile; accepting a query/body customer ID must not change that owner. Return the same full schema after a successful `PUT /customers/me`:

```json
{
  "customerId": "457dc4b2-c157-57ca-8516-15ec868bbb99",
  "email": "customer@example.com",
  "phone": { "callingCode": "+84", "number": "912345678" },
  "countryOfResidence": "VN",
  "birthday": "2001-04-06",
  "passportNumberMasked": null,
  "avatarUrl": null
}
```

`birthday` is an ISO `YYYY-MM-DD` string from the required stored date. Do not add an age rule. `passportNumberMasked` is a string or explicit null; an absent passport renders “Not provided”. **Decision (Tài, 13 Dec): the full passport number is never returned.** The Account service decrypts it and returns only the last 4 characters, the rest replaced by `•` (e.g. `"•••••1234"`); never return ciphertext. Never expose it in partner APIs, token claims or the header view model. No localStorage/sessionStorage persistence or response logging.

Profile PUT retains its published partial-update semantics despite the PUT verb: only supplied `phone` and `countryOfResidence` change. An empty object is a no-op returning the saved profile. Null/invalid values fail validation. Reject any non-allowlisted field (including email, birthday, passportNumberMasked, role, status and avatarUrl) with `400 VALIDATION_FAILED`, detail issue `not_editable`; never mass-assign a request into an entity. A successful response includes the new read-only fields unchanged. Phone uniqueness is enforced as in section 4. Apply all accepted changes atomically; no partial success.

FE loads own profile after CUSTOMER login or session restoration and shares the minimal display data required by the header. The exact store location is Edward's choice; keep passport/birthday out of generic header/auth persistence. Do not call customer-profile endpoints for ADMIN. After upload, replace the shared avatar URL with the successful upload response; a failed upload preserves the previous image. Logout/account switch clears all profile state and ignores stale responses from the previous session.

`avatarUrl` is null when no avatar exists. Display a generic avatar while loading or on image failure; an email initial can be used only if the email is already available. Because signed URLs expire, refresh `GET /customers/me` once per image-failure episode, then show fallback if the replacement image also fails. Reset this automatic retry budget only after an image successfully loads or a later explicit user retry, not merely because a new URL was returned. This supports later expiry without an infinite image/refetch loop. A fresh GET provides a new URL for the current object. A profile-load failure must not silently log the user out unless the auth layer confirms invalid credentials.

Membership still comes from `GET /subscriptions/me` through the Membership layer; it is not added to the profile response. Frontend subscription state does not replace backend Premium authorization.

## 8. Acceptance examples and handoff

These are **required future checks, not passed runtime results**:

1. Wrong password and unknown account produce the same 401 shape; pending account with wrong password does not get 403; correct pending password gets 403 without a session.
2. Mix email/phone failures; the fifth within the sliding window gets 423. Lock lasts 900 seconds without extension. At exactly expiry a new attempt is evaluated normally. FE handles 900, 60, missing header and resumed-tab countdown.
3. Concurrent duplicate phone creates/updates produce one owner; an unchanged own phone succeeds. Existing validation and SSO no-local-password behaviour remain intact.
4. Unknown/expired/used activation links give the same 400. At exactly 24 hours the token is expired. Concurrent consumption has one success; no session issued; unavailable dependency does not consume the token without activation.
5. Upload boundary: 5,242,880 bytes can pass size checks; +1 fails. MIME-spoofed SVG, GIF, WebP (Sprint 3), corrupt PNG, animated PNG and excessive dimensions/pixels fail appropriately. JPEG/PNG fixtures produce the agreed output; metadata is absent.
6. Avatar object-store/DB failures preserve a valid profile pointer. Two concurrent updates leave one valid current object. Signed URL loads in the browser outside Docker; expiry/refetch and logout races are handled.
7. GET/PUT include birthday and nullable `passportNumberMasked` (never the full number); attempts to edit either fail. User A cannot read/write user B. Profile JSON is not stored in persistent browser storage or an HTTP/service-worker cache; session-scoped memory is allowed and cleared on logout/account switch. ADMIN does not require a customer row.

Edward's current #44 mocks need these explicit updates after acceptance: add `birthday` and `passportNumberMasked`; replace `image/*` with JPEG/PNG only; preserve the existing `5 * 1024 * 1024` byte limit but label it MiB; model 422, expired/used activation, exact lock expiry and Retry-After. The existing 60-second mock countdown can remain a fixture for an already-partly-elapsed lock, not the initial lock duration. The mock's SVG data URL is only a placeholder asset and does not imply SVG uploads are allowed. Do not persist the new passport field via the mock's sessionStorage pattern; synthetic fixtures should follow the same non-persistence boundary.

Before implementation freeze: Tài and Edward review this addendum; update canonical internal contract and endpoint examples; synchronize mocks/services and #40/#41; record actual acceptance and review disposition. Do not mark #40/#44 complete merely because this draft exists. Expired-account recovery/resend and the separate browser-session transport decision remain explicit follow-ups.

## 9. Source record

- CP `origin/main` inspected at `451f320fc4abdf870978456a0e6de94edb7dd4a6`: [internal contract](Team12_API_Contract_Internal.md), [CP SRS v1.2](../milestone%20requirement/CustomerPortalSRS_v1.2.md), [data dictionary](../diagram/ERD%20docs/CP-data-dictionary.md), [team notes](../team-notes.md).
- Edward's `feature/44-account-pages-layout` at `b7e3c3412b077e2a3a60fdbe9d6547d7d3786d1b`: `docs/frontend/account-pages-layout.md` and `frontend/src/mocks/handlers/profile.js`. These are feature-branch proposals/mocks, not verified backend behaviour.
- #40 plan at `32950691140425edffd5c292de3bff23ecbdaaf9`: lock duration and session boundary; #41 PR #50 for SSO ticket lifecycle.
- OWASP Authentication and File Upload references linked above, consulted 12 December 2026. Used for security rationale, not for inventing university requirements. RentXE was not modified or executed; its differing session model is not imported here.

## 10. Draft verification

One independent AI review checked source consistency and the seven-question coverage. The primary author addressed its three findings: bound signed-avatar recovery per failure episode rather than per session; distinguish permitted memory state from prohibited persistent/HTTP caches; and clarify phone representation uniqueness versus international normalization. This is not a team-member approval. JSON examples, UTF-8, local document links and whitespace were checked. No backend, image codec, storage, browser or runtime tests were executed; the acceptance examples remain future evidence.
