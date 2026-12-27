import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): the Membership module's backend calls.
export const membershipService = {
  // GET /subscriptions/me → { membershipTier, activeFrom, activeTo, pricePaid, paymentRef, lastPurchase }
  getMine: () => httpClient.get(API_PATHS.subscriptions.mine),
}
