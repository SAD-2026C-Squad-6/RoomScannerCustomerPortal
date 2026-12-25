import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { ROUTES } from '../../shared/config/routes'
import { clearMockState, readMockState, writeMockState } from '../mockState'

// Mocks for the Payment module (card #43), from the API contract:
// POST /payments (External 7b) and GET /orders/{orderId} (Internal 7j).
//
// "Stripe" is skipped: checkoutUrl points straight back to our result page, so the whole
// flow can be clicked through locally. Use these order ids to see each result state:

export const MOCK_ORDER_IDS = {
  success: 'mock-order-success', // PENDING for 2 polls, then SUCCEEDED
  failed: 'mock-order-failed', // FAILED with an exact gateway cause
  slow: 'mock-order-slow', // stays PENDING → "Check again" after 2 minutes
  expired: 'mock-order-expired', // POST /payments → 409 ORDER_EXPIRED
  paid: 'mock-order-paid', // POST /payments → 409 ALREADY_PAID; the order itself is SUCCEEDED
  missing: 'mock-order-missing', // GET /orders/{orderId} → 404 ORDER_NOT_FOUND
}

const STATE = 'payment' // { [orderId]: { key, polls } }
const PENDING_POLLS = 2
const url = (path) => `${API_BASE_URL}${path}`
const error = (status, code, message, details = []) => HttpResponse.json({ code, message, details }, { status })

export function resetPaymentMocks() {
  clearMockState(STATE)
}

function order(orderId, overrides = {}) {
  return {
    orderId,
    bookingRef: null,
    providerId: '9daf4ec4-f022-5c60-857c-7075316d9512',
    providerName: 'Harborview Hostel',
    roomName: 'Single/Twin Bed',
    checkIn: '2026-12-04',
    checkOut: '2026-12-07',
    quantity: 1,
    total: { amount: 23400, currency: 'USD' }, // Harborview Single/Twin: 3 nights × $78
    status: 'DRAFT',
    returnPayoutStatus: null,
    reviewId: null,
    paymentStatus: 'NOT_STARTED',
    failureReason: null,
    expiresAt: new Date(Date.now() + 15 * 60 * 1000).toISOString(),
    ...overrides,
  }
}

export const paymentHandlers = [
  // POST /payments — Idempotency-Key header required; same key → same checkout page
  http.post(url(API_PATHS.payments.create), async ({ request }) => {
    const key = request.headers.get('Idempotency-Key')
    const { orderId } = await request.json()

    if (!key) return error(400, 'VALIDATION_FAILED', 'Idempotency-Key header is required.', [{ field: 'Idempotency-Key', issue: 'required' }])
    if (orderId === MOCK_ORDER_IDS.missing) return error(404, 'ORDER_NOT_FOUND', 'No such order.')
    if (orderId === MOCK_ORDER_IDS.expired) return error(409, 'ORDER_EXPIRED', 'This price hold has expired. Please start again.')
    if (orderId === MOCK_ORDER_IDS.paid) return error(409, 'ALREADY_PAID', 'This order has already been paid.')

    const state = readMockState(STATE, {})
    const open = state[orderId]
    if (open && open.key !== key && orderId !== MOCK_ORDER_IDS.failed) {
      return error(409, 'PAYMENT_IN_PROGRESS', 'A payment for this order is still open.')
    }
    state[orderId] = open?.key === key ? open : { key, polls: 0 }
    writeMockState(STATE, state)

    const draft = order(orderId)
    return HttpResponse.json(
      {
        orderId,
        paymentStatus: 'PENDING',
        amount: draft.total,
        checkoutUrl: `${ROUTES.paymentResult}?orderId=${encodeURIComponent(orderId)}`,
        checkoutExpiresAt: draft.expiresAt,
      },
      { status: 201 },
    )
  }),

  // GET /orders/{orderId} — the result page polls this while paymentStatus is PENDING
  http.get(url('/orders/:orderId'), ({ params }) => {
    const { orderId } = params
    if (orderId === MOCK_ORDER_IDS.missing) return error(404, 'ORDER_NOT_FOUND', 'No such order.')
    if (orderId === MOCK_ORDER_IDS.failed) {
      return HttpResponse.json(order(orderId, { paymentStatus: 'FAILED', failureReason: 'card_declined: insufficient_funds' }))
    }
    if (orderId === MOCK_ORDER_IDS.slow) return HttpResponse.json(order(orderId, { paymentStatus: 'PENDING' }))
    if (orderId === MOCK_ORDER_IDS.paid) {
      return HttpResponse.json(order(orderId, { paymentStatus: 'SUCCEEDED', status: 'AWAITING_PP' }))
    }

    const state = readMockState(STATE, {})
    const attempt = state[orderId]
    if (!attempt) return HttpResponse.json(order(orderId))

    attempt.polls += 1
    writeMockState(STATE, state)
    if (attempt.polls <= PENDING_POLLS) return HttpResponse.json(order(orderId, { paymentStatus: 'PENDING' }))
    return HttpResponse.json(order(orderId, { paymentStatus: 'SUCCEEDED', status: 'AWAITING_PP' }))
  }),
]
