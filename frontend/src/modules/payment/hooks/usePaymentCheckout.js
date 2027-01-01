import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ROUTES, toPaymentResult } from '../../../shared/config/routes'
import { useBookingDraftStore } from '../../../shared/state/bookingDraftStore'
import { usePremiumPurchaseStore } from '../../../shared/state/premiumPurchaseStore'
import { paymentAttempt } from '../services/paymentAttempt'
import { paymentCheckoutService } from '../services/paymentCheckoutService'

// Hook layer (FE-L03): starts a payment and sends the browser to Stripe. Keeps the Idempotency-Key (#43 §3.1, §3.4).
// Without an orderId it buys Premium.
//
//   pay()                        a new attempt, with a new key
//   pay({ isSameAttempt: true }) the attempt that was already started: the same key opens the same Stripe page
//   isAutomatic: true            the page starts it, not a button: a busy sign-in service is not asked again (contract §2)

const PREMIUM = 'premium'

// What each error shows. action: 'retry' (the same key again), 'room', 'search', or null.
const ERRORS = {
  ORDER_EXPIRED: { message: 'This price hold has expired. Please choose the room again.', action: 'room' },
  ORDER_NOT_FOUND: { message: "We couldn't find this booking.", action: 'search' },
  PAYMENT_GATEWAY_UNAVAILABLE: { message: 'The payment service is not responding. Try again.', action: 'retry' },
}
// Only a secure page, or our own site (the mocks skip Stripe), is opened: never a plain http: or javascript: address.
const NOT_SAFE = { message: "The payment page address isn't secure, so we didn't open it. Try again later.", action: null }
export function isSafeCheckoutUrl(checkoutUrl) {
  try {
    const target = new URL(checkoutUrl, window.location.origin)
    return target.protocol === 'https:' || target.origin === window.location.origin
  } catch {
    return false
  }
}
const UNREACHABLE = { message: "Can't reach the payment service. Try again.", action: 'retry' }
const inProgress = (what) => ({ message: `A ${what} is already in progress. Try again in a few minutes.`, action: null })

const start = (orderId, key, isAutomatic) =>
  orderId
    ? paymentCheckoutService.startBooking(orderId, key, isAutomatic)
    : paymentCheckoutService.startPremium(key, isAutomatic)

const startedNothing = (error) =>
  (error.status >= 400 && error.status < 500) || error.code === 'AUTH_DEPENDENCY_UNAVAILABLE'

// Starts the attempt. If an earlier one can still be paid, the backend refuses the new key: go on with the old one.
async function startAttempt(orderId, isSameAttempt, isAutomatic) {
  const purchase = orderId ?? PREMIUM
  const oldKey = paymentAttempt.read(purchase)
  const key = (isSameAttempt && oldKey) || crypto.randomUUID()
  paymentAttempt.save(purchase, key) // before the call: when the answer is lost, the same key must be sent again
  try {
    return await start(orderId, key, isAutomatic)
  } catch (error) {
    // A 4xx means that this key started nothing, so the key from before counts again (if there was one). So does
    // 503 AUTH_DEPENDENCY_UNAVAILABLE: the sign-in service was busy and the request was refused before anything began.
    // Any other 5xx or a lost answer keeps the new key: that payment may have started.
    if (startedNothing(error) && key !== oldKey) {
      if (oldKey) paymentAttempt.save(purchase, oldKey)
      else paymentAttempt.forget(purchase)
      if (error.code === 'PAYMENT_IN_PROGRESS' && oldKey) return start(orderId, oldKey, isAutomatic)
    }
    // The old key belongs to another account that used this tab.
    if (error.status === 400) paymentAttempt.forget(purchase)
    throw error
  }
}

export function usePaymentCheckout(orderId) {
  const navigate = useNavigate()
  const roomLink = useBookingDraftStore((state) => state.draft?.roomLink)
  const setSubscriptionId = usePremiumPurchaseStore((state) => state.setSubscriptionId)
  const [isStarting, setIsStarting] = useState(false)
  const [error, setError] = useState(null)

  // The browser's Back button can bring this page back exactly as it was left: "Opening Stripe…".
  useEffect(() => {
    const onPageShow = (event) => event.persisted && setIsStarting(false)
    window.addEventListener('pageshow', onPageShow)
    return () => window.removeEventListener('pageshow', onPageShow)
  }, [])

  const goToResult = () => navigate(orderId ? toPaymentResult(orderId) : ROUTES.premiumResult)

  const pay = async ({ isSameAttempt = false, isAutomatic = false } = {}) => {
    setIsStarting(true)
    setError(null)
    try {
      const checkout = await startAttempt(orderId, isSameAttempt, isAutomatic)
      if (!orderId) setSubscriptionId(checkout.subscriptionId)
      if (checkout.checkoutUrl && !isSafeCheckoutUrl(checkout.checkoutUrl)) {
        setIsStarting(false)
        setError(NOT_SAFE)
        return
      }
      if (checkout.checkoutUrl) {
        paymentCheckoutService.goToStripe(checkout.checkoutUrl) // the button stays off until the page is left
        return
      }
      goToResult() // already settled: there is no Stripe page to open any more
    } catch (failure) {
      setIsStarting(false)
      if (failure.code === 'ALREADY_PAID') goToResult()
      else if (failure.code === 'PAYMENT_IN_PROGRESS') setError(inProgress(orderId ? 'payment for this booking' : 'Premium purchase'))
      else setError(ERRORS[failure.code] ?? UNREACHABLE)
    }
  }

  const actions = {
    retry: { label: 'Try again', onClick: () => pay({ isSameAttempt: true }) },
    room: { label: 'Back to room', to: roomLink ?? ROUTES.search },
    search: { label: 'Back to search', to: ROUTES.search },
  }
  return { pay, isStarting, error: error && { message: error.message, action: actions[error.action] ?? null } }
}
