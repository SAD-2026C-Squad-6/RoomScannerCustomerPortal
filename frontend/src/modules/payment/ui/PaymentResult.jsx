import { useNavigate } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { paymentFailure } from '../../../shared/format/paymentFailure'
import { useBookingDraftStore } from '../../../shared/state/bookingDraftStore'
import { ResultStatePanel } from '../../../shared/ui'
import { usePaymentCheckout } from '../hooks/usePaymentCheckout'
import { usePaymentStatus } from '../hooks/usePaymentStatus'
import { CheckoutError } from './CheckoutError'
import { OrderSummary } from './OrderSummary'

// UI layer (FE-L02), wireframe §07 frame 2: one panel for each state of a booking payment (#43 §4).

export function PaymentResult() {
  const { orderId, state, order, isHoldOver, checkAgain } = usePaymentStatus()
  const { pay, isStarting, error } = usePaymentCheckout(orderId)
  const { draft, clearDraft } = useBookingDraftStore()
  const navigate = useNavigate()

  const roomLink = (draft?.orderId === orderId && draft?.roomLink) || ROUTES.search
  const backToRoom = { label: 'Back to room', to: roomLink }
  // No backend call: the hotel has no booking yet, and the draft order expires by itself (#43 §7).
  const cancelBooking = () => {
    clearDraft()
    navigate(roomLink)
  }

  const failure = paymentFailure(order?.failureReason)
  const panels = {
    processing: { isBusy: true, title: 'Confirming your payment…', message: 'This can take a few seconds.' },
    succeeded: {
      tone: 'success',
      title: 'Payment received',
      message: "Booking request sent to the hotel. You'll get a notification when the hotel confirms.",
      actions: [{ label: 'View my bookings', to: ROUTES.myBookings }],
    },
    failed: {
      tone: 'danger',
      title: 'Payment failed',
      message: `${failure.reason} ${isHoldOver ? 'Your price hold has expired.' : failure.advice}`,
      detail: failure.detail && `Reason from the payment provider: ${failure.detail}`,
      actions: [isHoldOver ? backToRoom : { label: 'Try again', onClick: () => pay(), disabled: isStarting }],
    },
    checking: { isBusy: true, title: 'Checking your payment…' },
    // The customer left Stripe's page and the payment is still open. It may also be a payment Stripe has not
    // reported yet, so nothing here says that nothing was charged. Once the 15-minute price hold is over, Stripe's
    // page is closed too (409 ORDER_EXPIRED), so "Back to payment" is left out (contract 7b, "The quote ran out").
    cancelled: {
      title: 'You left the payment page',
      message: `We haven't received a payment for this booking yet.${isHoldOver ? ' Your price hold has expired.' : ''}`,
      actions: [
        ...(isHoldOver ? [] : [{ label: 'Back to payment', onClick: () => pay({ isSameAttempt: true }), disabled: isStarting }]),
        { label: 'Check again', onClick: checkAgain },
        backToRoom,
        { label: 'Cancel booking', onClick: cancelBooking },
      ],
    },
    slow: { title: "We're still confirming your payment", actions: [{ label: 'Check again', onClick: checkAgain }] },
    notStarted: { title: 'This booking has not been paid yet', actions: [{ label: 'Go to payment', to: ROUTES.payment }] },
    notFound: { tone: 'danger', title: "We couldn't find this booking", actions: [{ label: 'Back to search', to: ROUTES.search }] },
    error: { tone: 'danger', title: "Can't check your payment", actions: [{ label: 'Check again', onClick: checkAgain }] },
  }

  return (
    <ResultStatePanel {...panels[state]}>
      {order && state !== 'notFound' && <OrderSummary order={order} />}
      <CheckoutError error={error} />
    </ResultStatePanel>
  )
}
