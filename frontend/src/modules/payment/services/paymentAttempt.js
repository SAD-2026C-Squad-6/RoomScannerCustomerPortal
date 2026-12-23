import { resetOnSessionChange } from '../../../shared/state/resetOnSessionChange'

// The Idempotency-Key of the current payment attempt, per order (or 'premium'). Private to the Payment module.
// In sessionStorage, because "Back to payment" must send the same key after the trip to Stripe, which reloads the app.
const PREFIX = 'payment.attempt.'
const nameOf = (purchase) => `${PREFIX}${purchase}`

export const paymentAttempt = {
  read: (purchase) => sessionStorage.getItem(nameOf(purchase)),
  save: (purchase, key) => sessionStorage.setItem(nameOf(purchase), key),
  forget: (purchase) => sessionStorage.removeItem(nameOf(purchase)),
}

// A new session never sends another account's keys.
resetOnSessionChange(() =>
  Object.keys(sessionStorage)
    .filter((name) => name.startsWith(PREFIX))
    .forEach((name) => sessionStorage.removeItem(name)),
)
