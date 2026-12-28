import { describe, expect, it } from 'vitest'
import { paymentFailure } from './paymentFailure'

describe('paymentFailure', () => {
  it.each([
    ['card_declined: insufficient_funds', "Your card doesn't have enough money."],
    ['expired_card', 'Your card has expired.'],
    ['checkout_expired', 'The payment page has expired.'],
    ['card_declined: something_new', "Your payment didn't go through."],
  ])('explains %s and keeps the exact cause', (failureReason, reason) => {
    expect(paymentFailure(failureReason)).toMatchObject({ reason, detail: failureReason })
  })

  it('never says that a card is reported stolen', () => {
    expect(paymentFailure('card_declined: stolen_card')).toMatchObject({
      reason: "Your payment didn't go through.",
      detail: 'card_declined',
    })
  })

  it('still answers without a cause', () => {
    expect(paymentFailure(null)).toMatchObject({ reason: "Your payment didn't go through.", detail: null })
  })
})
