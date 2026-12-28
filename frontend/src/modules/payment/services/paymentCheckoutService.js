import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'
import { browserNavigation } from '../../../shared/navigation/browserNavigation'

// Service layer (FE-L04): starts a Stripe checkout. The same key always gives the same Stripe page, so sending a
// request again can never charge twice.
const withKey = (key) => ({ headers: { 'Idempotency-Key': key } })

export const paymentCheckoutService = {
  // POST /payments → { orderId, paymentStatus, amount, checkoutUrl, checkoutExpiresAt }
  startBooking: (orderId, key) => httpClient.post(API_PATHS.payments.create, { orderId }, withKey(key)),
  // POST /subscriptions (no body: the price is fixed) → { subscriptionId, purchaseStatus, checkoutUrl, checkoutExpiresAt }
  startPremium: (key) => httpClient.post(API_PATHS.subscriptions.create, undefined, withKey(key)),
  // The card is entered only on Stripe's own page.
  goToStripe: (checkoutUrl) => browserNavigation.leaveTo(checkoutUrl),
}
