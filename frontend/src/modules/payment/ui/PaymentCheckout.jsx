import { useEffect, useRef } from 'react'
import { ROUTES } from '../../../shared/config/routes'
import { useBookingDraftStore } from '../../../shared/state/bookingDraftStore'
import { Button, ResultStatePanel } from '../../../shared/ui'
import { usePaymentCheckout } from '../hooks/usePaymentCheckout'
import { CheckoutError } from './CheckoutError'
import { OrderSummary } from './OrderSummary'

// UI layer (FE-L02), wireframes §07 frame 1 and §10 frame 2: what is bought, then "Pay with Stripe".
// mode 'booking' pays the booking draft; mode 'premium' buys `plan`. `isResuming` opens the Stripe page that the
// customer left, at once (Premium "Back to payment").

const timeOf = (iso) => new Date(iso).toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })

export function PaymentCheckout({ mode = 'booking', plan, isResuming = false }) {
  const draft = useBookingDraftStore((state) => state.draft)
  const isPremium = mode === 'premium'
  const { pay, isStarting, error } = usePaymentCheckout(isPremium ? undefined : draft?.orderId)

  const hasResumed = useRef(false)
  useEffect(() => {
    if (!isResuming || hasResumed.current) return
    hasResumed.current = true
    pay({ isSameAttempt: true })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isResuming])

  if (!isPremium && !draft) {
    return (
      <ResultStatePanel
        title="Your booking has expired"
        message="Please choose the room again."
        actions={[{ label: 'Back to search', to: ROUTES.search }]}
      />
    )
  }

  return (
    <section className="mx-auto flex max-w-xl flex-col gap-4">
      <h1 className="m-0">{isPremium ? 'Premium checkout' : 'Payment'}</h1>
      <OrderSummary order={draft} plan={isPremium ? plan : undefined} />
      {!isPremium && <p className="m-0">Price held until {timeOf(draft.expiresAt)} (15 minutes)</p>}
      <CheckoutError error={error} />
      <Button disabled={isStarting} onClick={() => pay()}>{isStarting ? 'Opening Stripe…' : 'Pay with Stripe'}</Button>
      <p className="m-0 text-sm text-gray-600">You enter your card on Stripe&apos;s secure page. RoomScanner never sees it.</p>
    </section>
  )
}
