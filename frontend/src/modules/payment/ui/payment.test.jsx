import { act, cleanup, fireEvent, render, screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { MOCK_ORDER_IDS, resetPaymentMocks } from '../../../mocks/handlers/payment'
import { server } from '../../../mocks/server'
import { API_BASE_URL } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'
import { useAuthStore } from '../../../shared/state/authStore'
import { useBookingDraftStore } from '../../../shared/state/bookingDraftStore'
import { PaymentCheckout, PaymentResult } from '..'
import { paymentCheckoutService } from '../services/paymentCheckoutService'

// The booking payment (#43 §3 – §4): UI → hook → service → the MSW mocks. Only the trip to Stripe is replaced.

const PLAN = { name: 'Premium membership', price: { amount: 10000, currency: 'USD' }, priceLabel: '$100 / year', validityMonths: 12 }
const ROOM_LINK = '/providers/p/rooms/r?cityId=AU-SYD'
const draftOf = (orderId) => ({
  orderId, providerName: 'Harborview Hostel', roomName: 'Single/Twin Bed', checkIn: '2099-01-15', checkOut: '2099-01-18',
  nights: 3, quantity: 1, adults: 2, children: 1, total: { amount: 23400, currency: 'USD' },
  expiresAt: new Date(Date.now() + 900_000).toISOString(), roomLink: ROOM_LINK,
})
const saveDraft = (orderId) => useBookingDraftStore.getState().setDraft(draftOf(orderId))
const keyOf = (orderId) => sessionStorage.getItem(`payment.attempt.${orderId}`)

function renderAt(url) {
  const router = createMemoryRouter(
    [
      { path: '/payment', element: <PaymentCheckout /> },
      { path: '/payment/result', element: <PaymentResult /> },
      { path: '*', element: <p>Another page</p> },
    ],
    { initialEntries: [url] },
  )
  render(<RouterProvider router={router} />)
  return router
}
const press = (name) => fireEvent.click(screen.getByRole('button', { name }))
const title = (name) => screen.findByRole('heading', { level: 1, name })

let goToStripe
beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  sessionStorage.clear()
  resetPaymentMocks()
  useBookingDraftStore.getState().clearDraft()
  goToStripe = vi.spyOn(paymentCheckoutService, 'goToStripe').mockImplementation(() => {})
})
afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  vi.useRealTimers()
})

describe('PaymentCheckout', () => {
  it('shows the booking, then opens Stripe and keeps the key', async () => {
    saveDraft(MOCK_ORDER_IDS.success)
    renderAt('/payment')
    const summary = screen.getByRole('region', { name: 'Order summary' }).textContent
    expect(summary).toContain('Harborview Hostel')
    expect(summary).toContain('2 adults, 1 child')
    expect(summary).toContain('$234')
    press('Pay with Stripe')
    await vi.waitFor(() => expect(goToStripe).toHaveBeenCalledWith(`/payment/result?orderId=${MOCK_ORDER_IDS.success}`))
    expect(keyOf(MOCK_ORDER_IDS.success)).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Opening Stripe…' }).disabled).toBe(true) // no double click
  })

  it('shows a Premium discount and the total in US dollars and cents', () => {
    const usd = (amount) => ({ amount, currency: 'USD' })
    useBookingDraftStore.getState().setDraft({
      ...draftOf(MOCK_ORDER_IDS.success), subtotal: usd(23400), discount: usd(2340), total: usd(21060),
    })
    renderAt('/payment')
    const summary = screen.getByRole('region', { name: 'Order summary' }).textContent
    expect(summary).toContain('$234')
    expect(summary).toContain('−$23.40')
    expect(summary).toContain('$210.60')
  })

  it('says that the booking has expired when there is no draft', () => {
    renderAt('/payment')
    expect(screen.getByRole('link', { name: 'Back to search' })).toBeTruthy()
  })

  it('goes back to the room when the price hold is over, and to the result when it is already paid', async () => {
    saveDraft(MOCK_ORDER_IDS.expired)
    renderAt('/payment')
    press('Pay with Stripe')
    expect((await screen.findByRole('link', { name: 'Back to room' })).getAttribute('href')).toBe(ROOM_LINK)
    cleanup()

    saveDraft(MOCK_ORDER_IDS.paid)
    renderAt('/payment')
    press('Pay with Stripe')
    expect(await title('Payment received')).toBeTruthy()
  })

  it.each([
    ['Stripe is down', () => HttpResponse.json({ code: 'PAYMENT_GATEWAY_UNAVAILABLE' }, { status: 502 }), 'The payment service is not responding. Try again.'],
    ['the answer is lost', () => HttpResponse.error(), "Can't reach the payment service. Try again."],
  ])('sends the same key again when %s', async (_, failure, message) => {
    const keys = []
    server.use(
      http.post(`${API_BASE_URL}/payments`, ({ request }) => {
        keys.push(request.headers.get('Idempotency-Key'))
        return keys.length === 1 ? failure() : HttpResponse.json({ checkoutUrl: '/stripe' }, { status: 201 })
      }),
    )
    saveDraft('o-1')
    renderAt('/payment')
    press('Pay with Stripe')
    expect((await screen.findByRole('alert')).textContent).toContain(message)
    press('Try again')
    await vi.waitFor(() => expect(goToStripe).toHaveBeenCalledWith('/stripe'))
    expect(keys[1]).toBe(keys[0])
  })

  it.each(['http://checkout.example.com/pay', 'javascript:alert(1)'])('does not open a checkout address that is not secure: %s', async (checkoutUrl) => {
    server.use(http.post(`${API_BASE_URL}/payments`, () => HttpResponse.json({ checkoutUrl }, { status: 201 })))
    saveDraft('o-1')
    renderAt('/payment')
    press('Pay with Stripe')
    expect((await screen.findByRole('alert')).textContent).toContain("isn't secure")
    expect(goToStripe).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Pay with Stripe' }).disabled).toBe(false)
  })

  it('opens a Stripe address on https', async () => {
    server.use(http.post(`${API_BASE_URL}/payments`, () => HttpResponse.json({ checkoutUrl: 'https://checkout.stripe.com/c/pay/cs_test_1' }, { status: 201 })))
    saveDraft('o-1')
    renderAt('/payment')
    press('Pay with Stripe')
    await vi.waitFor(() => expect(goToStripe).toHaveBeenCalledWith('https://checkout.stripe.com/c/pay/cs_test_1'))
  })

  it('continues the open payment when a new key is refused', async () => {
    saveDraft(MOCK_ORDER_IDS.success)
    renderAt('/payment')
    press('Pay with Stripe')
    await vi.waitFor(() => expect(goToStripe).toHaveBeenCalledTimes(1))
    const key = keyOf(MOCK_ORDER_IDS.success)
    cleanup()
    renderAt('/payment')
    press('Pay with Stripe')
    await vi.waitFor(() => expect(goToStripe).toHaveBeenCalledTimes(2))
    expect(keyOf(MOCK_ORDER_IDS.success)).toBe(key)
  })

  // Nhật Anh's finding on #86 (29 Dec): the sign-in service was busy, so the new key started nothing.
  it("keeps the open payment's key after 503 AUTH_DEPENDENCY_UNAVAILABLE, so Try again goes back to it", async () => {
    saveDraft(MOCK_ORDER_IDS.success)
    renderAt('/payment')
    press('Pay with Stripe')
    await vi.waitFor(() => expect(goToStripe).toHaveBeenCalledTimes(1))
    const key = keyOf(MOCK_ORDER_IDS.success)
    cleanup()

    const sent = []
    server.events.on('request:start', ({ request }) => {
      if (request.method === 'POST') sent.push(request.headers.get('Idempotency-Key'))
    })
    server.use(
      http.post(`${API_BASE_URL}/payments`, () =>
        HttpResponse.json({ code: 'AUTH_DEPENDENCY_UNAVAILABLE', message: 'Busy.' }, { status: 503 }), { once: true }),
    )
    renderAt('/payment')
    press('Pay with Stripe')
    expect(await screen.findByText("Can't reach the payment service. Try again.")).toBeTruthy()
    expect(keyOf(MOCK_ORDER_IDS.success)).toBe(key)

    press('Try again')
    await vi.waitFor(() => expect(goToStripe).toHaveBeenCalledTimes(2))
    expect(sent.at(-1)).toBe(key) // the same Stripe page, not a new purchase
    server.events.removeAllListeners()
  })
})

// The page that starts the Premium payment by itself (?resume=true) is not the customer trying again (contract §2).
describe.each([
  [503, 'AUTH_DEPENDENCY_UNAVAILABLE', {}],
  [429, 'AUTH_RATE_LIMITED', { 'Retry-After': '1' }],
])('PaymentCheckout for Premium, after the service for a new token was busy (%i)', (status, code, headers) => {
  const expired = () => HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'Expired' }, { status: 401 })
  let refreshCalls
  let purchases

  beforeEach(async () => {
    vi.useFakeTimers({ toFake: ['Date'] }) // only the clock: answers still come in real time
    refreshCalls = 0
    purchases = 0
    server.use(
      http.get(`${API_BASE_URL}/private`, expired),
      http.post(`${API_BASE_URL}/subscriptions`, () => {
        purchases += 1
        return expired()
      }),
      http.post(`${API_BASE_URL}/auth/refresh`, () => {
        refreshCalls += 1
        return HttpResponse.json({ code, message: 'Busy' }, { status, headers })
      }),
    )
    useAuthStore.getState().setSession({ accessToken: 'old', role: 'CUSTOMER' })
    await expect(httpClient.get('/private')).rejects.toMatchObject({ status })
    vi.setSystemTime(Date.now() + 2_000) // Retry-After is over
    expect(refreshCalls).toBe(1)
  })
  afterEach(() => useAuthStore.getState().clearSession())

  const checkout = (isResuming) => <PaymentCheckout mode="premium" plan={PLAN} isResuming={isResuming} />
  const open = (initialEntries, initialIndex) => {
    const router = createMemoryRouter(
      [
        { path: '/premium/checkout', element: checkout(false) },
        { path: '/premium/resume', element: checkout(true) },
        { path: '/other', element: <p>Another page</p> },
      ],
      { initialEntries, initialIndex },
    )
    render(<RouterProvider router={router} />)
    return router
  }

  it('does not ask again when going back resumes the payment, but does for "Try again"', async () => {
    const router = open(['/premium/resume', '/other'], 1)
    await act(() => router.navigate(-1))
    expect((await screen.findByRole('alert')).textContent).toContain("Can't reach the payment service")
    expect(purchases).toBe(1)
    expect(refreshCalls).toBe(1)
    press('Try again')
    await vi.waitFor(() => expect(refreshCalls).toBe(2))
    expect(purchases).toBe(2)
  })

  it('asks once more for "Pay with Stripe"', async () => {
    open(['/premium/checkout'])
    press('Pay with Stripe')
    await screen.findByRole('alert')
    expect(purchases).toBe(1)
    expect(refreshCalls).toBe(2)
  })
})

describe('PaymentResult', () => {
  const resultOf = (orderId, more = '') => `/payment/result?orderId=${orderId}${more}`
  const pass = (ms) => act(() => vi.advanceTimersByTimeAsync(ms))
  const answerWith = (overrides) => {
    const calls = []
    server.use(
      http.get(`${API_BASE_URL}/orders/:orderId`, ({ params }) => {
        calls.push(params.orderId)
        return HttpResponse.json({ ...draftOf(params.orderId), paymentStatus: 'PENDING', failureReason: null, ...overrides })
      }),
    )
    return calls
  }

  it('keeps asking while the payment is pending, and clears the draft only after success', async () => {
    saveDraft(MOCK_ORDER_IDS.success)
    renderAt('/payment')
    press('Pay with Stripe')
    await vi.waitFor(() => expect(goToStripe).toHaveBeenCalled())
    cleanup()
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'], shouldAdvanceTime: true })
    renderAt(resultOf(MOCK_ORDER_IDS.success))
    await title('Confirming your payment…')
    expect(useBookingDraftStore.getState().draft).not.toBeNull()
    await pass(2_100)
    await pass(2_100)
    await title('Payment received')
    expect(useBookingDraftStore.getState().draft).toBeNull()
    expect(keyOf(MOCK_ORDER_IDS.success)).toBeNull()
  })

  it('shows the exact cause, and offers another try only while the price is held', async () => {
    renderAt(resultOf(MOCK_ORDER_IDS.failed))
    const alert = (await screen.findByRole('alert')).textContent
    expect(alert).toContain("Your card doesn't have enough money. Try another card.")
    expect(alert).toContain('card_declined: insufficient_funds')
    press('Try again')
    await vi.waitFor(() => expect(goToStripe).toHaveBeenCalled())
    cleanup()

    answerWith({ paymentStatus: 'FAILED', failureReason: 'expired', expiresAt: '2020-01-01T00:00:00Z' })
    renderAt(resultOf('o-2'))
    expect((await screen.findByRole('alert')).textContent).toContain('Your price hold has expired.')
    expect(screen.queryByRole('button', { name: 'Try again' })).toBeNull()
    expect(screen.getByRole('link', { name: 'Back to room' })).toBeTruthy()
  })

  it('asks once after "cancelled": still PENDING goes back to the same payment, asks again, or drops the booking', async () => {
    const calls = answerWith({})
    saveDraft(MOCK_ORDER_IDS.success)
    sessionStorage.setItem(`payment.attempt.${MOCK_ORDER_IDS.success}`, 'key-1')
    const router = renderAt(resultOf(MOCK_ORDER_IDS.success, '&cancelled=true'))
    await title('Checking your payment…')
    await title('You left the payment page')
    expect(screen.getByText("We haven't received a payment for this booking yet.")).toBeTruthy()
    expect(screen.queryByText(/Nothing was charged/)).toBeNull()
    press('Back to payment')
    await vi.waitFor(() => expect(goToStripe).toHaveBeenCalled())
    expect(keyOf(MOCK_ORDER_IDS.success)).toBe('key-1')
    expect(calls).toHaveLength(1)
    press('Check again')
    await vi.waitFor(() => expect(calls).toHaveLength(2))
    expect(screen.getByRole('link', { name: 'Back to room' })).toBeTruthy()

    press('Cancel booking')
    expect(await screen.findByText('Another page')).toBeTruthy()
    expect(router.state.location.pathname + router.state.location.search).toBe(ROOM_LINK)
    expect(useBookingDraftStore.getState().draft).toBeNull()
  })

  it('after "cancelled" no longer offers the payment page once the price hold is over', async () => {
    answerWith({ expiresAt: '2020-01-01T00:00:00Z' })
    renderAt(resultOf('o-5', '&cancelled=true'))
    await title('You left the payment page')
    expect(screen.getByText("We haven't received a payment for this booking yet. Your price hold has expired.")).toBeTruthy()
    expect(screen.queryByRole('button', { name: 'Back to payment' })).toBeNull()
    expect(screen.getByRole('button', { name: 'Check again' })).toBeTruthy()
    expect(screen.getByRole('link', { name: 'Back to room' })).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Cancel booking' })).toBeTruthy()
  })

  it('after "cancelled" shows an expired payment page, or a payment that went through meanwhile', async () => {
    saveDraft('o-3')
    answerWith({ paymentStatus: 'FAILED', failureReason: 'checkout_expired' })
    renderAt(resultOf('o-3', '&cancelled=true'))
    await title('Payment failed')
    expect(screen.getByRole('alert').textContent).toContain('The payment page has expired. Please try again.')
    expect(screen.queryByRole('heading', { name: 'You left the payment page' })).toBeNull()
    cleanup()

    answerWith({ paymentStatus: 'SUCCEEDED' })
    renderAt(resultOf('o-3', '&cancelled=true'))
    await title('Payment received')
    expect(useBookingDraftStore.getState().draft).toBeNull()
  })

  it('after "cancelled" shows the usual panels for a booking never paid, a missing one, or no answer', async () => {
    renderAt(resultOf('never-paid', '&cancelled=true'))
    await title('This booking has not been paid yet')
    cleanup()
    renderAt(resultOf(MOCK_ORDER_IDS.missing, '&cancelled=true'))
    await title("We couldn't find this booking")
    cleanup()
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'], shouldAdvanceTime: true })
    server.use(http.get(`${API_BASE_URL}/orders/:orderId`, () => HttpResponse.json({ code: 'INTERNAL' }, { status: 500 })))
    renderAt(resultOf('o-4', '&cancelled=true'))
    await title('Checking your payment…')
    for (let second = 0; second < 130; second += 1) await pass(1_000)
    await title("We're still confirming your payment")
    expect(screen.queryByText(/Nothing was charged/)).toBeNull()
  })

  it('does not wait for a booking that was never paid, or that does not exist', async () => {
    renderAt(resultOf('never-paid'))
    await title('This booking has not been paid yet')
    cleanup()
    renderAt(resultOf(MOCK_ORDER_IDS.missing))
    await title("We couldn't find this booking")
  })

  it.each([408, 429])('keeps asking after a %s, which passes', async (status) => {
    let calls = 0
    server.use(
      http.get(`${API_BASE_URL}/orders/:orderId`, ({ params }) => {
        calls += 1
        if (calls === 1) return HttpResponse.json({ code: 'TOO_MANY', message: 'Wait.' }, { status, headers: { 'Retry-After': '3' } })
        return HttpResponse.json({ ...draftOf(params.orderId), paymentStatus: 'SUCCEEDED', failureReason: null })
      }),
    )
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'], shouldAdvanceTime: true })
    renderAt(resultOf('o-4'))
    await title('Confirming your payment…')
    await pass(2_100)
    expect(calls).toBe(1) // waits the 3 s of Retry-After, not the usual 2 s
    await pass(1_000)
    await title('Payment received')
  })

  it('stops after 2 minutes, and "Check again" starts over', async () => {
    const calls = answerWith({})
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'], shouldAdvanceTime: true })
    renderAt(resultOf('o-3'))
    await title('Confirming your payment…')
    for (let second = 0; second < 130; second += 1) await pass(1_000)
    await title("We're still confirming your payment")
    const asked = calls.length // at once, 15 times in the first 30 s, then every 5 s until 2 minutes
    expect(asked).toBe(1 + 15 + 18)
    await pass(10_000)
    expect(calls).toHaveLength(asked)
    press('Check again')
    await title('Confirming your payment…')
    expect(calls.length).toBeGreaterThan(asked)
  })

  it('pauses while the tab is hidden and asks once when it is shown again', async () => {
    const calls = answerWith({})
    const hidden = vi.spyOn(document, 'hidden', 'get').mockReturnValue(false)
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'], shouldAdvanceTime: true })
    renderAt(resultOf('o-4'))
    await vi.waitFor(() => expect(calls).toHaveLength(1))
    await pass(100)
    hidden.mockReturnValue(true)
    fireEvent(document, new Event('visibilitychange'))
    await pass(20_000)
    expect(calls).toHaveLength(1)
    hidden.mockReturnValue(false)
    fireEvent(document, new Event('visibilitychange'))
    await vi.waitFor(() => expect(calls).toHaveLength(2))
  })
})
