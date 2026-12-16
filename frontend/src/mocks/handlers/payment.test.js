import { beforeEach, describe, expect, it } from 'vitest'
import { API_PATHS } from '../../shared/config/apiPaths'
import { httpClient } from '../../shared/http/httpClient'
import { MOCK_ORDER_IDS, resetPaymentMocks } from './payment'

// The payment mocks must answer like the API contract (7b, 7j), so pages built on them
// keep working when the real backend replaces them.

const pay = (orderId, key) =>
  httpClient.post(API_PATHS.payments.create, { orderId }, { headers: key ? { 'Idempotency-Key': key } : {} })
const getOrder = (orderId) => httpClient.get(API_PATHS.orders.byId(orderId))

describe('payment mocks', () => {
  beforeEach(() => {
    window.history.replaceState({}, '', 'http://localhost:3000/')
    resetPaymentMocks()
  })

  it('opens a checkout page that returns to our result page', async () => {
    const res = await pay(MOCK_ORDER_IDS.success, 'key-1')
    expect(res).toMatchObject({ orderId: MOCK_ORDER_IDS.success, paymentStatus: 'PENDING' })
    expect(res.amount).toEqual({ amount: 36000, currency: 'AUD' })
    expect(res.checkoutUrl).toBe(`/payment/result?orderId=${MOCK_ORDER_IDS.success}`)
  })

  it('is PENDING for two polls, then SUCCEEDED', async () => {
    await pay(MOCK_ORDER_IDS.success, 'key-1')
    expect((await getOrder(MOCK_ORDER_IDS.success)).paymentStatus).toBe('PENDING')
    expect((await getOrder(MOCK_ORDER_IDS.success)).paymentStatus).toBe('PENDING')
    expect(await getOrder(MOCK_ORDER_IDS.success)).toMatchObject({ paymentStatus: 'SUCCEEDED', status: 'AWAITING_PP' })
  })

  it('returns the same page for the same key, and 409 PAYMENT_IN_PROGRESS for a new key', async () => {
    const first = await pay(MOCK_ORDER_IDS.success, 'key-1')
    await expect(pay(MOCK_ORDER_IDS.success, 'key-1')).resolves.toMatchObject({ checkoutUrl: first.checkoutUrl })
    await expect(pay(MOCK_ORDER_IDS.success, 'key-2')).rejects.toMatchObject({ status: 409, code: 'PAYMENT_IN_PROGRESS' })
  })

  it('shows the exact cause when the payment failed', async () => {
    await expect(getOrder(MOCK_ORDER_IDS.failed)).resolves.toMatchObject({
      paymentStatus: 'FAILED',
      failureReason: 'card_declined: insufficient_funds',
    })
  })

  it('shows an already paid order as SUCCEEDED', async () => {
    await expect(pay(MOCK_ORDER_IDS.paid, 'key-1')).rejects.toMatchObject({ status: 409, code: 'ALREADY_PAID' })
    await expect(getOrder(MOCK_ORDER_IDS.paid)).resolves.toMatchObject({ paymentStatus: 'SUCCEEDED', status: 'AWAITING_PP' })
  })

  it.each([
    [MOCK_ORDER_IDS.expired, 409, 'ORDER_EXPIRED'],
    [MOCK_ORDER_IDS.paid, 409, 'ALREADY_PAID'],
    [MOCK_ORDER_IDS.missing, 404, 'ORDER_NOT_FOUND'],
  ])('rejects %s with %i %s', async (orderId, status, code) => {
    await expect(pay(orderId, 'key-1')).rejects.toMatchObject({ status, code })
  })

  it('requires an Idempotency-Key', async () => {
    await expect(pay(MOCK_ORDER_IDS.success)).rejects.toMatchObject({ status: 400 })
  })
})
