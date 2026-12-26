import { useSearchParams } from 'react-router-dom'
import { usePolling } from '../../../shared/hooks/usePolling'
import { usePremiumPurchaseStore } from '../../../shared/state/premiumPurchaseStore'
import { membershipService } from '../services/membershipService'
import { saveMembership } from './useMembership'

// Hook layer (FE-L03): the result of a Premium purchase (#43 §5.3).
// state: 'processing' | 'succeeded' | 'failed' | 'cancelled' | 'slow' | 'unknown' | 'error'
// 'unknown': the latest purchase is not the one this tab started, so its result is not shown as this one's (5a).

const STATES = { PENDING_PAYMENT: 'processing', PAID: 'succeeded', FAILED: 'failed' }

export function usePremiumStatus() {
  const [params] = useSearchParams()
  const isCancelled = params.get('cancelled') === 'true'
  const subscriptionId = usePremiumPurchaseStore((store) => store.subscriptionId)

  const { answer, error, hasTimedOut, checkAgain } = usePolling({
    isEnabled: !isCancelled,
    ask: async () => {
      const membership = await membershipService.getMine()
      saveMembership(membership) // so Events and the header know at once
      const { lastPurchase } = membership
      const isThisPurchase = subscriptionId && lastPurchase?.subscriptionId === subscriptionId
      return { membership, purchase: isThisPurchase ? lastPurchase : null }
    },
    isPending: ({ purchase }) => purchase?.purchaseStatus === 'PENDING_PAYMENT',
  })

  let state = 'processing'
  if (isCancelled) state = 'cancelled'
  else if (error) state = 'error'
  else if (hasTimedOut) state = 'slow'
  else if (answer) state = STATES[answer.purchase?.purchaseStatus] ?? 'unknown'

  return {
    state,
    activeTo: answer?.membership.activeTo ?? null,
    failureReason: answer?.purchase?.failureReason ?? null,
    checkAgain,
  }
}
