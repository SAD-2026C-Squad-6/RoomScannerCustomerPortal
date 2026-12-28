import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { resetMembershipMocks, setMockPremiumCase } from '../mocks/handlers/membership'
import { paymentCheckoutService } from '../modules/payment/services/paymentCheckoutService'
import { useAuthStore } from '../shared/state/authStore'
import { useMembershipStore } from '../shared/state/membershipStore'
import { usePremiumPurchaseStore } from '../shared/state/premiumPurchaseStore'
import { PremiumCheckoutPage } from './PremiumCheckoutPage'
import { PremiumPage } from './PremiumPage'
import { PremiumResultPage } from './PremiumResultPage'

// Buying Premium (#43 §5): the plans, the checkout (Payment module) and the result (Membership module) together.

function renderAt(url) {
  const router = createMemoryRouter(
    [
      { path: '/premium', element: <PremiumPage /> },
      { path: '/premium/checkout', element: <PremiumCheckoutPage /> },
      { path: '/premium/result', element: <PremiumResultPage /> },
    ],
    { initialEntries: [url] },
  )
  render(<RouterProvider router={router} />)
  return router
}
const title = (name, options) => screen.findByRole('heading', { level: 1, name }, options)
const KEY = 'payment.attempt.premium'

let goToStripe
beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  sessionStorage.clear()
  resetMembershipMocks()
  usePremiumPurchaseStore.getState().setSubscriptionId(null)
  useMembershipStore.getState().clearMembership()
  useAuthStore.getState().setSession({ accessToken: 't', role: 'CUSTOMER' })
  goToStripe = vi.spyOn(paymentCheckoutService, 'goToStripe').mockImplementation(() => {})
})
afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

async function buy() {
  renderAt('/premium/checkout')
  expect(screen.getByRole('region', { name: 'Order summary' }).textContent).toContain('$100 / year, valid 12 months')
  fireEvent.click(screen.getByRole('button', { name: 'Pay with Stripe' }))
  await vi.waitFor(() => expect(goToStripe).toHaveBeenCalledWith('/premium/result'))
  cleanup()
}

// Presses "Check again" until the page shows the given title (each press is one more read of the mock).
async function checkAgainUntil(name) {
  await vi.waitFor(
    async () => {
      const done = screen.queryByRole('heading', { level: 1, name })
      if (!done) fireEvent.click(screen.getByRole('button', { name: 'Check again' }))
      expect(await title(name, { timeout: 300 })).toBeTruthy()
    },
    { timeout: 3_000 },
  )
}

describe('Premium pages', () => {
  it('offers Premium to a Standard customer, and again after it has expired', async () => {
    renderAt('/premium')
    expect((await screen.findByRole('link', { name: 'Buy Premium' })).getAttribute('href')).toBe('/premium/checkout')
    cleanup()
    setMockPremiumCase('expired')
    renderAt('/premium')
    expect(await screen.findByText('Expired on Nov 1, 2026')).toBeTruthy()
    expect(screen.getByRole('link', { name: 'Buy Premium again' })).toBeTruthy()
  })

  it('activates Premium after the payment, and the plans page knows it', async () => {
    await buy()
    renderAt('/premium/result')
    await title('Confirming your payment…')
    await title('Premium activated', { timeout: 6_000 })
    expect(useMembershipStore.getState().isPremium).toBe(true)
    cleanup()
    renderAt('/premium')
    expect((await screen.findByRole('status')).textContent).toBeTruthy()
    expect(await screen.findByText(/Your Premium is active until/)).toBeTruthy()
    expect(screen.queryByRole('link', { name: /Buy Premium/ })).toBeNull()
  }, 10_000)

  it('shows the exact cause of a failed payment', async () => {
    setMockPremiumCase('failed')
    await buy()
    renderAt('/premium/result')
    const alert = (await screen.findByRole('alert', {}, { timeout: 6_000 })).textContent
    expect(alert).toContain("Your card doesn't have enough money. Try another card.")
    expect(alert).toContain('card_declined: insufficient_funds')
    expect(screen.getByRole('link', { name: 'Try again' }).getAttribute('href')).toBe('/premium/checkout')
  }, 10_000)

  it('"Back to payment" opens the same Stripe page with the same key', async () => {
    await buy()
    const key = sessionStorage.getItem(KEY)
    renderAt('/premium/result?cancelled=true')
    fireEvent.click(await screen.findByRole('link', { name: 'Back to payment' }))
    await vi.waitFor(() => expect(goToStripe).toHaveBeenCalledTimes(2))
    expect(sessionStorage.getItem(KEY)).toBe(key)
  })

  it('after "cancelled" asks the backend once, and shows a payment that arrives later', async () => {
    await buy()
    renderAt('/premium/result?cancelled=true')
    await title('Checking your payment…')
    await title('You left the payment page')
    expect(screen.getByText("We haven't received a payment for your Premium yet.")).toBeTruthy()
    expect(screen.queryByText(/Nothing was charged/)).toBeNull()
    // The mock answers PENDING_PAYMENT twice, then PAID: like a payment Stripe reports a little late.
    await checkAgainUntil('Premium activated')
    expect(useMembershipStore.getState().isPremium).toBe(true)
  })

  it('after "cancelled" shows a failed payment with its cause', async () => {
    setMockPremiumCase('failed')
    await buy()
    renderAt('/premium/result?cancelled=true')
    await title('You left the payment page')
    await checkAgainUntil('Payment failed')
    expect(screen.getByRole('alert').textContent).toContain('card_declined: insufficient_funds')
  })

  it('does not show the result of a purchase that this tab did not start', async () => {
    await buy()
    usePremiumPurchaseStore.getState().setSubscriptionId('another-purchase')
    renderAt('/premium/result')
    await title("We can't show the result of this purchase here")
  })

  it('explains a purchase that is open somewhere else', async () => {
    await buy()
    sessionStorage.removeItem(KEY) // e.g. the other tab was closed
    renderAt('/premium/checkout')
    fireEvent.click(screen.getByRole('button', { name: 'Pay with Stripe' }))
    expect((await screen.findByRole('alert')).textContent).toBe('A Premium purchase is already in progress. Try again in a few minutes.')
  })
})
