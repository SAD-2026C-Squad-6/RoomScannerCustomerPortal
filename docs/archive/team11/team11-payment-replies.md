# Team 12 (Customer Portal): our replies to your payment document

> **Archived 30 Dec 2026.** Kept as the record of what each team wrote. The result is in part 5 of
> [`team11-agreements.md`](../../team11-agreements.md#payments): use that one.

**Replied:** 26 Dec 2026 · **To:** Team 11's "RoomScanner payment specification" of 26 Dec

Thanks for the document. It matches how we built our side, and our answer to all six points is **yes**. Each one repeats what
you asked, so you don't need your document open next to this.

## Your six points

**1. The shared Stripe account**
- **You asked us to confirm:** you manage it, turn on Stripe Connect, and send us its test key privately.
- **Our reply:** yes. Please send the normal secret test key (`sk_test_…`): we create the checkout pages and read the
  payments with it. You don't need to register a webhook endpoint for us. Our backend has no public address, so we
  receive the events through Stripe's command line tool (`stripe listen`) with the same key.

**2. The returns account**
- **You asked us to confirm:** we manage the one test account that receives every return. You create it, and we finish its
  setup through your link.
- **Our reply:** yes. Send us the link, and we'll tell you when the account can receive transfers.

**3. `paymentRef`**
- **You asked us to confirm:** it is the Stripe PaymentIntent ID (`pi_…`).
- **Our reply:** yes. `paidAt` is the time Stripe charged the card, not the time we send you the booking.

**4. Labels on Stripe objects**
- **You asked us to confirm:** each team sets `metadata.system` to `cp` or `pp` and ignores webhook events with the other
  label.
- **Our reply:** yes. Our booking payments will carry `system=cp`, `cpOrderId`, `customerId` and `quoteId`, and our Premium
  payments `system=cp`. We also add two fields for ourselves (`purpose` and `idempotencyKey`), which you can ignore.

**5. Trying a failed return again**
- **You asked us to confirm:** we accept `PENDING` after `FAILED` when the `version` is higher.
- **Our reply:** yes. The booking then shows the return as pending again.

**6. Only USD**
- **You asked us to confirm:** all prices, payments and returns are in USD, and the shared account settles in USD.
- **Our reply:** yes. We refuse to charge a quote in any other currency.

## Your joint tests

- **Test 2 (declined card):** Stripe's own checkout page shows the reason, and the customer can try another card there. You
  receive nothing until a payment succeeds.
- **Returns:** we'll pay with `4000 0000 0000 0077` in the joint tests, so the money is available for the return at once.

## What we need from you

Both sent privately, please:

- the Stripe test key (point 1);
- the setup link for the returns account (point 2).
