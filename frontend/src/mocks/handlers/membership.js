import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { ROUTES } from '../../shared/config/routes'
import { clearMockState, readMockState, writeMockState } from '../mockState'

// Mocks for Premium (card #43), from the API contract (Internal 5a):
// POST /subscriptions and GET /subscriptions/me.
//
// Starts as STANDARD. After POST /subscriptions the purchase is PENDING_PAYMENT for
// 2 reads of GET /subscriptions/me, then PAID and the customer is PREMIUM for one year.
// checkoutUrl points straight back to /premium/result ("Stripe" is skipped).

const STATE = 'membership' // { purchase: { subscriptionId, key, polls } | null }
const PENDING_POLLS = 2

// Which story the mock plays. Change it here (then open the site in a new tab, so an old mock
// purchase is forgotten), or call setMockPremiumCase() in a test.
//   'success'  PENDING_PAYMENT twice, then PREMIUM
//   'failed'   PENDING_PAYMENT twice, then FAILED with an exact gateway cause
//   'slow'     stays PENDING_PAYMENT → "Check again" after 2 minutes
//   'expired'  starts as STANDARD with an old end date; buying again works as in 'success'
let premiumCase = 'success'
export const setMockPremiumCase = (value) => {
  premiumCase = value
}

const url = (path) => `${API_BASE_URL}${path}`

export function resetMembershipMocks() {
  clearMockState(STATE)
  premiumCase = 'success'
}

// Has the mock customer bought Premium? The event mocks ask this, so /events and the header always agree.
export function hasMockMembership() {
  const { purchase } = readMockState(STATE, { purchase: null })
  return premiumCase === 'success' && purchase !== null && purchase.polls > PENDING_POLLS
}

const today = () => new Date().toISOString().slice(0, 10)
const inOneYear = () => {
  const d = new Date()
  d.setFullYear(d.getFullYear() + 1)
  return d.toISOString().slice(0, 10)
}

export const membershipHandlers = [
  // POST /subscriptions — no body; Idempotency-Key header required
  http.post(url(API_PATHS.subscriptions.create), ({ request }) => {
    const key = request.headers.get('Idempotency-Key')
    if (!key) {
      return HttpResponse.json(
        { code: 'VALIDATION_FAILED', message: 'Idempotency-Key header is required.', details: [{ field: 'Idempotency-Key', issue: 'required' }] },
        { status: 400 },
      )
    }

    const state = readMockState(STATE, { purchase: null })
    const open = state.purchase
    const stillPending = open && (premiumCase === 'slow' || open.polls < PENDING_POLLS)
    if (stillPending && open.key !== key) {
      return HttpResponse.json(
        { code: 'PAYMENT_IN_PROGRESS', message: 'Another Premium purchase is still waiting for payment.', details: [] },
        { status: 409 },
      )
    }
    if (!open || open.key !== key) {
      state.purchase = { subscriptionId: `mock-sub-${Date.now()}`, key, polls: 0 }
      writeMockState(STATE, state)
    }

    return HttpResponse.json(
      {
        subscriptionId: state.purchase.subscriptionId,
        purchaseStatus: 'PENDING_PAYMENT',
        checkoutUrl: ROUTES.premiumResult,
        checkoutExpiresAt: new Date(Date.now() + 30 * 60 * 1000).toISOString(),
      },
      { status: 201 },
    )
  }),

  // GET /subscriptions/me
  http.get(url(API_PATHS.subscriptions.mine), () => {
    const state = readMockState(STATE, { purchase: null })
    const purchase = state.purchase
    const standard = { membershipTier: 'STANDARD', activeFrom: null, activeTo: null, pricePaid: null, paymentRef: null }

    // After Premium ends, the backend answers STANDARD but keeps the dates of the last period
    if (premiumCase === 'expired') {
      standard.activeFrom = '2025-11-01'
      standard.activeTo = '2026-11-01'
    }

    if (!purchase) {
      const oldPurchase = { subscriptionId: 'mock-sub-old', purchaseStatus: 'PAID', failureReason: null }
      return HttpResponse.json({ ...standard, lastPurchase: premiumCase === 'expired' ? oldPurchase : null })
    }

    purchase.polls += 1
    writeMockState(STATE, state)
    if (premiumCase === 'slow' || purchase.polls <= PENDING_POLLS) {
      return HttpResponse.json({
        ...standard,
        lastPurchase: { subscriptionId: purchase.subscriptionId, purchaseStatus: 'PENDING_PAYMENT', failureReason: null },
      })
    }
    if (premiumCase === 'failed') {
      return HttpResponse.json({
        ...standard,
        lastPurchase: {
          subscriptionId: purchase.subscriptionId,
          purchaseStatus: 'FAILED',
          failureReason: 'card_declined: insufficient_funds',
        },
      })
    }
    return HttpResponse.json({
      membershipTier: 'PREMIUM',
      activeFrom: today(),
      activeTo: inOneYear(),
      pricePaid: { amount: 10000, currency: 'USD' },
      paymentRef: 'pay_mock_01',
      lastPurchase: { subscriptionId: purchase.subscriptionId, purchaseStatus: 'PAID', failureReason: null },
    })
  }),
]
