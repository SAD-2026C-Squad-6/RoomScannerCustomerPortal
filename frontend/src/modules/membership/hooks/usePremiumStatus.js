import { useSearchParams } from 'react-router-dom'
import { usePolling } from '../../../shared/hooks/usePolling'
import { usePremiumPurchaseStore } from '../../../shared/state/premiumPurchaseStore'
import { membershipService } from '../services/membershipService'
import { saveMembership } from './useMembership'

// Hook layer (FE-L03): the result of a Premium purchase (#43 §5.3).
// state: 'checking' | 'processing' | 'succeeded' | 'failed' | 'cancelled' | 'slow' | 'unknown' | 'error'
// After the back arrow on Stripe's page (cancelled=true) it still reads GET /subscriptions/me, once (contract 7b):
//   checking   the backend has not answered yet
//   cancelled  this purchase is still PENDING_PAYMENT: the customer left, no payment has reached us yet
// 'unknown': the latest purchase is not the one this tab started, so its result is not shown as this one's (5a).

const STATES = { PENDING_PAYMENT: 'processing', PAID: 'succeeded', FAILED: 'failed' }

export function usePremiumStatus() {
  const [params] = useSearchParams()
  const isCancelled = params.get('cancelled') === 'true'
  const subscriptionId = usePremiumPurchaseStore((store) => store.subscriptionId)

  const { answer, error, hasTimedOut, checkAgain } = usePolling({
    ask: async () => {
      const membership = await membershipService.getMine()
      saveMembership(membership) // so Events and the header know at once
      const { lastPurchase } = membership
      const isThisPurchase = subscriptionId && lastPurchase?.subscriptionId === subscriptionId
      return { membership, purchase: isThisPurchase ? lastPurchase : null }
    },
    // After "cancelled" it asks once only: nobody is paying. "Check again" asks again.
    isPending: ({ purchase }) => !isCancelled && purchase?.purchaseStatus === 'PENDING_PAYMENT',
  })

  const status = answer?.purchase?.purchaseStatus
  let state = 'processing'
  if (error) state = 'error'
  else if (hasTimedOut) state = 'slow' // also after "cancelled" when the server keeps failing
  else if (isCancelled && !answer) state = 'checking'
  else if (isCancelled && status === 'PENDING_PAYMENT') state = 'cancelled'
  else if (answer) state = STATES[status] ?? 'unknown'

  return {
    state,
    activeTo: answer?.membership.activeTo ?? null,
    failureReason: answer?.purchase?.failureReason ?? null,
    checkAgain,
  }
}
