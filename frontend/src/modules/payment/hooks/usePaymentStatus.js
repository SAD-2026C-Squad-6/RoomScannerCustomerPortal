import { useSearchParams } from 'react-router-dom'
import { usePolling } from '../../../shared/hooks/usePolling'
import { useBookingDraftStore } from '../../../shared/state/bookingDraftStore'
import { paymentAttempt } from '../services/paymentAttempt'
import { paymentStatusService } from '../services/paymentStatusService'

// Hook layer (FE-L03): the result of a booking payment (#43 §3.2 – §4, contract 7b). Coming back from Stripe proves
// nothing: only the backend's paymentStatus counts, also after the back arrow on Stripe's page (cancelled=true).
// state: 'checking' | 'processing' | 'succeeded' | 'failed' | 'cancelled' | 'slow' | 'notStarted' | 'notFound' | 'error'
//   checking   cancelled=true, the backend has not answered yet
//   cancelled  cancelled=true and the payment is still PENDING: the customer left, no payment has reached us yet

const STATES = { PENDING: 'processing', SUCCEEDED: 'succeeded', FAILED: 'failed', NOT_STARTED: 'notStarted' }

export function usePaymentStatus() {
  const [params] = useSearchParams()
  const orderId = params.get('orderId')
  const isCancelled = params.get('cancelled') === 'true'
  const draft = useBookingDraftStore((store) => store.draft)

  const { answer, error, hasTimedOut, checkAgain } = usePolling({
    isEnabled: Boolean(orderId),
    ask: async () => {
      const order = await paymentStatusService.getOrder(orderId)
      if (order.paymentStatus === 'SUCCEEDED') {
        // The draft is finished only now (FP5). Another booking's draft stays.
        const { draft: current, clearDraft } = useBookingDraftStore.getState()
        if (current?.orderId === orderId) clearDraft()
        paymentAttempt.forget(orderId)
      }
      return { order, isHoldOver: Date.parse(order.expiresAt) <= Date.now() }
    },
    // After "cancelled" it asks once only: nobody is paying, so there is nothing to wait for. "Check again" asks again.
    isPending: ({ order }) => !isCancelled && order.paymentStatus === 'PENDING',
  })

  const status = answer?.order.paymentStatus
  let state = STATES[status] ?? 'processing'
  if (!orderId || error?.status === 404) state = 'notFound'
  else if (error) state = 'error'
  else if (hasTimedOut) state = 'slow' // also after "cancelled" when the server keeps failing
  else if (isCancelled && !answer) state = 'checking'
  else if (isCancelled && status === 'PENDING') state = 'cancelled'

  return {
    orderId,
    state,
    // Until the backend answers, the summary comes from the draft.
    order: answer?.order ?? (draft?.orderId === orderId ? draft : null),
    isHoldOver: answer?.isHoldOver ?? false,
    checkAgain,
  }
}
