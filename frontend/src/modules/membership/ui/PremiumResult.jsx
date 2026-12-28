import { ROUTES } from '../../../shared/config/routes'
import { formatDay } from '../../../shared/format/formatDate'
import { paymentFailure } from '../../../shared/format/paymentFailure'
import { ResultStatePanel } from '../../../shared/ui'
import { usePremiumStatus } from '../hooks/usePremiumStatus'

// UI layer (FE-L02), wireframe §10 frame 4: one panel for each state of a Premium purchase (#43 §4).
// Paying again is a link to the checkout page, so this module never needs the Payment module.

export function PremiumResult() {
  const { state, activeTo, failureReason, checkAgain } = usePremiumStatus()
  const checkAgainButton = { label: 'Check again', onClick: checkAgain }

  const failure = paymentFailure(failureReason)
  const panels = {
    processing: { isBusy: true, title: 'Confirming your payment…', message: 'This can take a few seconds.' },
    succeeded: {
      tone: 'success',
      title: 'Premium activated',
      message: activeTo && `Active until ${formatDay(activeTo)}.`,
      actions: [{ label: 'Go to events', to: ROUTES.events }],
    },
    failed: {
      tone: 'danger',
      title: 'Payment failed',
      message: `${failure.reason} ${failure.advice}`,
      detail: failure.detail && `Reason from the payment provider: ${failure.detail}`,
      actions: [{ label: 'Try again', to: ROUTES.premiumCheckout }],
    },
    checking: { isBusy: true, title: 'Checking your payment…' },
    // Still open: it may also be a payment Stripe has not reported yet, so nothing here says that nothing was charged.
    cancelled: {
      title: 'You left the payment page',
      message: "We haven't received a payment for your Premium yet.",
      actions: [{ label: 'Back to payment', to: `${ROUTES.premiumCheckout}?resume=true` }, checkAgainButton],
    },
    slow: { title: "We're still confirming your payment", actions: [checkAgainButton] },
    unknown: {
      title: "We can't show the result of this purchase here",
      message: 'Your Premium page always shows your current membership.',
      actions: [{ label: 'Go to Premium', to: ROUTES.premium }, checkAgainButton],
    },
    error: { tone: 'danger', title: "Can't check your payment", actions: [checkAgainButton] },
  }
  return <ResultStatePanel {...panels[state]} />
}
