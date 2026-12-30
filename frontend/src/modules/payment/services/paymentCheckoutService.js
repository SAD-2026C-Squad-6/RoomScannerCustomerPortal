import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'
import { browserNavigation } from '../../../shared/navigation/browserNavigation'

// Service layer (FE-L04): starts a Stripe checkout. The same key always gives the same Stripe page, so sending a
// request again can never charge twice. isAutomatic: no button was pressed (see refusalToRetryNow in session.js).
const optionsOf = (key, isAutomatic) => ({ headers: { 'Idempotency-Key': key }, isAutomatic })

export const paymentCheckoutService = {
  // POST /payments → { orderId, paymentStatus, amount, checkoutUrl, checkoutExpiresAt }
  startBooking: (orderId, key, isAutomatic) =>
    httpClient.post(API_PATHS.payments.create, { orderId }, optionsOf(key, isAutomatic)),
  // POST /subscriptions (no body: the price is fixed) → { subscriptionId, purchaseStatus, checkoutUrl, checkoutExpiresAt }
  startPremium: (key, isAutomatic) =>
    httpClient.post(API_PATHS.subscriptions.create, undefined, optionsOf(key, isAutomatic)),
  // The card is entered only on Stripe's own page.
  goToStripe: (checkoutUrl) => browserNavigation.leaveTo(checkoutUrl),
}
