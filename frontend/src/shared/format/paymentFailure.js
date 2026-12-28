// A failed payment in plain words. The API sends the gateway's exact cause, such as
// "card_declined: insufficient_funds"; it is still shown in small text (CP-MONEY-M01).

const ANOTHER_CARD = 'Try another card.'
const CAUSES = {
  insufficient_funds: { reason: "Your card doesn't have enough money.", advice: ANOTHER_CARD },
  expired_card: { reason: 'Your card has expired.', advice: ANOTHER_CARD },
  incorrect_cvc: { reason: 'The security code of your card is wrong.', advice: 'Check it and try again.' },
  checkout_expired: { reason: 'The payment page has expired.', advice: 'Please try again.' },
}
const OTHER = { reason: "Your payment didn't go through.", advice: 'Try again or use another card.' }

// Stripe asks not to tell the person paying that a card is reported lost, stolen or used for fraud.
const CONFIDENTIAL = ['lost_card', 'stolen_card', 'pickup_card', 'fraudulent']

// → { reason, advice, detail }. `detail` is the gateway's own text, or null.
export function paymentFailure(failureReason) {
  const cause = failureReason?.split(':').at(-1).trim()
  if (CONFIDENTIAL.includes(cause)) return { ...OTHER, detail: 'card_declined' }
  return { ...(CAUSES[cause] ?? OTHER), detail: failureReason ?? null }
}
