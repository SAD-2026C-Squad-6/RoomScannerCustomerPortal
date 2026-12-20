// The Idempotency-Key of the current payment attempt, per order (or 'premium'). Private to the Payment module.
// In sessionStorage, because "Back to payment" must send the same key after the trip to Stripe, which reloads the app.
const nameOf = (purchase) => `payment.attempt.${purchase}`

export const paymentAttempt = {
  read: (purchase) => sessionStorage.getItem(nameOf(purchase)),
  save: (purchase, key) => sessionStorage.setItem(nameOf(purchase), key),
  forget: (purchase) => sessionStorage.removeItem(nameOf(purchase)),
}
