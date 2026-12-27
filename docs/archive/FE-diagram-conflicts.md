# Frontend diagrams: conflicts with the API contract and the backend diagrams

**Reviewed:** 1 Dec 2026 · **Sheets:** "FE Container", "FE Booking Component", "FE Payment Component" in [`CP-diagram.drawio`](../diagram/m1_diagram/CP-diagram.drawio) · **Drawn by:** Edward, Nhật Anh (#17)
**Approach:** keep the frontend design. Where the frontend sheets and the contract disagree, the contract and our backend sheets change to match. The frontend sheets get text edits at most; nothing is redrawn.
**Status:** fixes 1–5 are done (1 Dec 2026): in the contract (`docs/api-contract/` Endpoints, Internal and External, copied to SharedDocumentation), on our three backend sheets, and in the backend docs. The frontend-sheet items (section 7 and the note in fix 5) were applied the same day, with Liv's go, and the two questions at the end were decided and written into the contract. Left to do: tell Edward and Nhật Anh.

The frontend sheets already follow the frontend rules: UI → hook → service → HTTP library in every module, shared Common UI (Button, Input, Label), and Zustand as a separate state layer. Booking + Payment is also a valid pair for the two component diagrams. The conflicts below are about *what* the frontend talks to, not how the sheets are built.

## Summary

| # | Conflict | Fix | Frontend sheets |
|---|---|---|---|
| 1 | Payment goes through Stripe's hosted checkout page; the contract expects a card token from our own page | Contract: `POST /payments` and `POST /subscriptions` return a checkout link; the Stripe webhook gives the result | No change |
| 2 | The payment result page reads a status that no endpoint provides | Contract: new `GET /orders/{orderId}` | No change |
| 3 | The booking detail modal loads one booking; no endpoint for that either | Same new endpoint | No change |
| 4 | Google sign-in: Google sends a code to the backend; the contract has the frontend send Google's ID token | Contract: Google's code flow (three new endpoints); `POST /auth/sso/register` takes a one-time ticket | No change |
| 5 | Note: "the booking order is sent to the backend only after successful payment" | Contract: one line saying what "booking draft" and "booking order" mean | Done: two-word edit |
| 6 | Service names vs contract endpoints | Nothing to change; mapping table below | No change |
| 7 | Diagram details: two loose lines, a few labels, names, no title or key | — | Done: small text edits, two lines re-attached |

---

## 1. Payment: Stripe's hosted checkout page

**Frontend sheets (FE Container, FE Payment):** the backend creates a Stripe checkout session ("Creates checkout session"). The browser goes to Stripe's page ("Redirects browser to Stripe"), and Stripe sends it back to a result page ("Returns browser to result page"). Stripe also tells the backend by webhook ("Sends payment webhook"). Premium uses the same path ("Premium checkout").

**Contract today:** the frontend gets a `paymentToken` from a card widget on our own page and sends it to `POST /payments` (7b) or `POST /subscriptions` (5a). The answer, SUCCEEDED or FAILED, comes back straight away. The backend sheets match the contract ("Create / confirm payment"; Stripe adapter "Creates and confirms PaymentIntents").

**Fix: change the contract to the hosted checkout page**
- **`POST /payments` (7b):** body `{ "orderId" }`; the `Idempotency-Key` header stays. The backend creates a checkout session for the order total, read on the server. It answers `201 { orderId, paymentStatus: "PENDING", checkoutUrl, checkoutExpiresAt }`.
  - A retry with the same key returns the same checkout page, so the customer is never charged twice.
  - Only one checkout page per order can be open at a time, as the data model already enforces.
  - `paymentToken` is removed.
- **`POST /subscriptions` (5a):** same shape. It answers `201 { subscriptionId, purchaseStatus: "PENDING_PAYMENT", checkoutUrl, checkoutExpiresAt }`. `GET /subscriptions/me` shows `PAID` with `activeFrom` / `activeTo` once the webhook confirms.
- **Stripe webhook (7i):** the webhook becomes the only source of the result. The browser coming back is never trusted; that's already a rule in the data dictionary. Events:
  - `checkout.session.completed` → SUCCEEDED. `paymentRef` is still the payment's Stripe PaymentIntent id.
  - `payment_intent.payment_failed` → the exact cause of each failed try is kept. The customer can try another card on Stripe's page.
  - `checkout.session.expired` → FAILED.
- **Return links:** Stripe's success and cancel links go to the frontend's payment result page with the `orderId` (`/payment/result?orderId=…`, plus `&cancelled=true` from the cancel link), or to `/premium/result` (plus `?cancelled=true`) for Premium. Decided on 1 Dec and written into the contract (see the answers at the end).
- **Quote expiry:** the backend closes a booking's checkout page at the order's `expiresAt` (the quote's 15 minutes). Stripe's own shortest page lifetime is 30 minutes, so the backend has to close the page itself. A Premium page stays open for 30 minutes.

**Still meets the requirements:**
- Pay first, then book: `booking.create` waits for the webhook.
- The exact failure cause is kept in `failure_reason` and shown through fix 2.
- No double charge: one checkout page per key.
- Card details never touch our frontend.

**Data model:** no change. `payment_attempt.status` already has `PENDING`, and `premium_subscription.purchase_status` already has `PENDING_PAYMENT`.

**Group 11:** nothing changes for them. They still receive only `paymentRef` (the Stripe PaymentIntent id), and only after the payment succeeds, as agreed.

**Our backend sheets (text only):**
- Container: the Stripe line "Create / confirm payment" becomes "Create checkout session".
- Booking & payment: the Stripe box, the Stripe adapter, the two Stripe lines, the Payment controller, the "Pay first, then book" note, and the "Activate Premium" hover text (Premium is now always activated by the webhook).

## 2. The payment result page has no endpoint

**Frontend sheet (FE Payment):** `usePaymentStatus` "Reads orderId from URL, PROCESSING state" and `paymentStatusService` "Gets payment order status".

**Contract today:** nothing reads one order or one payment.

**Fix: new endpoint `GET /orders/{orderId}` (7j)**
- Returns only the customer's own orders; another customer's order gives 404.
- Returns the same fields as one booking in `GET /bookings/me` (7f), plus:
  - `paymentStatus`: `NOT_STARTED | PENDING | SUCCEEDED | FAILED`;
  - `failureReason`: the exact gateway cause;
  - `expiresAt`.
- `status` can also be `DRAFT`, for an unpaid order.
- The result page asks again while the status is `PENDING`.
- "Try again" is a new `POST /payments` with a new key; note 3 on the sheet already says this.

**Our backend sheets:** the Booking controller lists the new endpoint (box text and hover text). The payment status and failure cause are kept with the payment attempts, so one new line, Booking controller → Payment internal API "Payment status", shows where the endpoint reads them.

## 3. The booking detail modal has no endpoint

**Frontend sheet (FE Booking):** `BookingDetail` → `useBookingDetails` → `bookingDetailService` "Get one booking details API".

**Contract today:** only `GET /bookings/me` (the whole list).

**Fix:** the new `GET /orders/{orderId}` from fix 2 also serves this. One endpoint covers both frontend services.

## 4. Google sign-in uses Google's code flow

**Frontend sheet (FE Container):**
- Auth module → Backend "Initiates SSO login".
- Backend → Google "Redirects browser to SSO".
- Google → Backend "Returns authorization code".
- Backend → Auth module "Returns authentication result".

**Contract today:** the frontend gets Google's ID token itself and sends it to `POST /auth/sso/register`. The backend container shows Account → Google "Verify ID token". There's also a gap: no endpoint signs in an existing Google account.

**Fix: change the contract to the code flow**
1. `GET /auth/sso/google`: the browser opens it, and the backend sends it on to Google's sign-in page (with `state` and PKCE).
2. `GET /auth/sso/google/callback?code=…&state=…`: Google sends the browser back here. The backend swaps the code for Google's tokens and checks the ID token, the same check as today.
3. The backend sends the browser to the frontend's sign-in result page with a one-time `ticket` (valid for 10 minutes, so a new customer has time to fill in the missing fields; kept in Auth Redis) and `next = LOGIN | REGISTER`.
4. `POST /auth/sso/session { ticket }` → `{ accessToken, tokenType, expiresIn, refreshToken, role }`, the same as `POST /auth/login`, for an existing Google account. This fills the gap.
5. `POST /auth/sso/register { ticket, countryOfResidence, birthday }`: as today, but the ticket replaces `idToken`, so the browser never holds Google's tokens. It now also returns the session (access and refresh token + role), because the ticket is used up and the customer would otherwise have to sign in with Google a second time.

**Data model:** no change. `sso_identity` still stores Google's `sub` after the ID-token check.

**Our backend sheets:**
- Container line Account → Google "Verify ID token" becomes "Exchange code, verify ID token · HTTPS (OIDC)".
- Container doc, workflow 3.1.

**Frontend sheet:** no change.
- Steps 4 and 5 go through the HTTP library like every other call.
- "Initiates SSO login" is a page redirect, not an API call, so it rightly skips the HTTP library.

**Setup:** register the callback address in the Google Cloud console. The client secret stays on the backend.

## 5. Payment note (2)

**Frontend sheet (FE Payment):** "The booking order is sent to the backend only after successful payment."

**Contract:** the backend already holds the order before payment: `POST /orders` (7g) creates the draft order with the quote. What waits for the payment is the booking sent to the Provider Portal.

**Fix:**
- **Contract:** one line under 7g: the frontend's "booking draft" is this draft order (`orderId`, total, `expiresAt`); "booking order" means `booking.create` to the Provider Portal.
- **Frontend sheet:** done. Note (2) now says "to the Provider Portal".

## 6. Service names and contract endpoints (no conflict)

| Frontend service | Contract endpoint |
|---|---|
| `bookingQuoteService` "Availability and price API" | `POST /orders` (7g): PP's quote + draft order. It fails if the rooms are no longer free |
| `myBookingsService` "List my bookings API" | `GET /bookings/me` (7f): the server already returns the three groups |
| `bookingCancelService` "Cancellation request API" | `POST /orders/{orderId}/cancel` (7h) |
| `bookingDetailService` "Get one booking details API" | `GET /orders/{orderId}` (new, fix 3) |
| `paymentCheckoutService` "Creates checkout session" | `POST /payments` for a booking · `POST /subscriptions` for Premium (fix 1) |
| `paymentStatusService` "Gets payment order status" | `GET /orders/{orderId}` (fix 2) · Premium result page: `GET /subscriptions/me` |
| Socket client "Live notifications" | `WS /ws/notifications` |
| Notification module "Bell, toast, notification list" | `GET /notifications`, `POST /notifications/{id}/read` |

## 7. Diagram details

All applied on 1 Dec, with Liv's go: text edits, two lines re-attached, and a title and key on each sheet. Nothing was redrawn or moved.

| # | Sheet | Item | Edit (done) |
|---|---|---|---|
| 7.1 | FE Container | Two lines aren't attached at their start ("Redirects browser to SSO", "Returns checkout URL / payment status"), so they come loose when a box moves | Both now start at the backend box and look the same as before |
| 7.2 | FE Container | Payment module → Backend "Requests checkout session" skips the HTTP library, which the frontend rule asks backend calls to use. FE Payment already routes it through the HTTP library | The label is now "Requests checkout session (via HTTP library)" |
| 7.3 | FE Container | Three lines into Shared state have no label | "Read token, save refreshed token" (HTTP library) · "Read access token" (Socket client) · "Read role and Premium" (Security config), taken from the table next to them |
| 7.4 | All three | The backend is "Backend [Container: Spring Boot, REST API]" on FE Container but "Backend [Customer Portal subsystem, abstract]" on the other two, while the backend sheets say "Customer Portal backend". The frontend is a "[Software System]" on FE Container. Stripe is "Stripe (sandbox)" on one sheet and "Payment gateway" on another, and Google is "Google SSO" | "Customer Portal backend [Container: Spring Boot / Java]"; "Customer Portal frontend [Container: React · Vite]"; "Stripe [External payment sandbox]"; "Google Identity [External · OpenID Connect]" |
| 7.5 | All three | No title or key. The dashed lines on FE Payment aren't explained. "(planned)" appears only on the Payment module label | Each sheet has a title and a short key (the FE Payment key explains the dashed lines); "(planned)" is removed |
| 7.6 | FE Container | Replies are drawn as their own arrows ("Returns …"), unlike the backend sheets | No change to the lines. After fixes 1 and 4, three of them are real browser redirects; the FE Container key says arrows show calls, browser redirects and replies |
| 7.7 | Backend sheets (ours) | Our frontend box says "[React application]" | Done: "[React · Vite]" on all three backend sheets, to match the frontend sheets |

---

## What changes where

- **Contract** (`docs/api-contract/`, then copied to SharedDocumentation):
  - `Team12_API_Endpoints.md`: summary table; SSO sections; 5a; 7b; one line in 7g; 7i; new 7j `GET /orders/{orderId}`.
  - `Team12_API_Contract_Internal.md`: the same sections, except 7b.
  - `Team12_API_Contract_External.md`: 7b and its summary row, because it repeats this internal endpoint.
- **Backend sheets in `CP-diagram.drawio`** (done; text edits plus one new line):
  - "BE Container v2": the Stripe line, the Google line, the frontend box.
  - "BE - Booking and Payment": the Stripe box, the Stripe adapter, the two Stripe lines, the Payment and Booking controllers, the note, the "Activate Premium" hover text, the frontend box, and the new line Booking controller → Payment internal API "Payment status" (fix 2).
  - "BE-Noti & Event": the frontend box.
- **Backend docs:**
  - [`CP-backend-container.md`](../diagram/m1_diagram/BE%20docs/CP-backend-container.md): §2.5, §3.1, §3.2.
  - [`BE-component-diagrams.md`](../diagram/m1_diagram/BE%20docs/BE-component-diagrams.md): lines and flows.
- **Data model:** no change (see fixes 1 and 4).
- **Group 11:** nothing to change. Only internal endpoints change. The payment reference and "pay first, then book" stay as agreed.
- **Frontend sheets** (done): the section 7 items and the note in fix 5.

## Trade-offs

- **The payment result always comes from the webhook,** so the result page shows "processing" for a moment. In local development Stripe can't reach `localhost`; forward the webhook with the Stripe CLI (`stripe listen --forward-to localhost:<port>/webhooks/stripe`).
- **The backend has four more endpoints to build in Milestone 2:** `GET /orders/{orderId}` and the three SSO endpoints. `POST /auth/sso/session` also fills an existing gap.
- **The partner-contract deadline has passed.** These are internal endpoints, and nothing Group 11 uses changes. But `External.md` repeats the internal payment endpoint, so that copy changes too.

## Questions for the frontend pair (decided 1 Dec)

Liv decided both on 1 Dec, and they are now in the contract (7b, 5a and the Google sign-in section). To tell Edward and Nhật Anh:

1. **Page addresses** (where Stripe and the backend send the browser back):
   - booking: `/payment/result?orderId=…`, plus `&cancelled=true` from Stripe's cancel link;
   - Premium: `/premium/result`, plus `?cancelled=true` from the cancel link;
   - Google sign-in: `/auth/sso/result?ticket=…&next=LOGIN|REGISTER`, or `?error=SSO_FAILED`.
2. **How often the result page asks again** while the payment is still pending (`paymentStatus` `PENDING`, or `purchaseStatus` `PENDING_PAYMENT` for Premium):
   - every 2 seconds for the first 30 seconds, then every 5 seconds, for at most 2 minutes; stop as soon as there is a final result;
   - after 2 minutes, stop and say the payment is still being confirmed, with a "Check again" button;
   - pause while the browser tab is hidden, and ask once when it is shown again;
   - with `cancelled=true`, don't ask again. "Back to payment" resends the request with the **same** Idempotency-Key, which opens the same Stripe page; a new key gets `409 PAYMENT_IN_PROGRESS` while that page is open. After `FAILED`, "Try again" uses a new key.
