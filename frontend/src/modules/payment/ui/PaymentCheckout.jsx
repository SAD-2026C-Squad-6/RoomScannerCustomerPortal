import { useEffect, useRef } from 'react'
import { ROUTES } from '../../../shared/config/routes'
import { useBookingDraftStore } from '../../../shared/state/bookingDraftStore'
import { Button, PageHeader, ResultStatePanel } from '../../../shared/ui'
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
    pay({ isSameAttempt: true, isAutomatic: true })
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
    <section className="mx-auto flex max-w-xl flex-col gap-5">
      <PageHeader
        eyebrow={isPremium ? 'Membership' : 'Booking'}
        title={isPremium ? 'Premium checkout' : 'Payment'}
        description="Check what you pay for, then pay on Stripe's secure page."
      />
      <OrderSummary order={draft} plan={isPremium ? plan : undefined} />
      {!isPremium && (
        <p className="m-0 flex items-center gap-2 rounded-xl border border-amber-100 bg-amber-50 px-4 py-3 text-sm text-amber-800">
          <ClockIcon />
          Price held until {timeOf(draft.expiresAt)} (15 minutes)
        </p>
      )}
      <CheckoutError error={error} />
      <Button disabled={isStarting} onClick={() => pay()}>{isStarting ? 'Opening Stripe…' : 'Pay with Stripe'}</Button>
      <p className="m-0 flex items-start justify-center gap-2 text-center text-sm text-gray-600">
        <LockIcon />
        You enter your card on Stripe&apos;s secure page. RoomScanner never sees it.
      </p>
    </section>
  )
}

const ClockIcon = () => (
  <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" className="shrink-0">
    <circle cx="12" cy="12" r="9" />
    <path d="M12 7v5l3 2" />
  </svg>
)

const LockIcon = () => (
  <svg aria-hidden="true" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" className="mt-0.5 shrink-0">
    <rect x="5" y="11" width="14" height="9" rx="2" />
    <path d="M8 11V8a4 4 0 0 1 8 0v3" />
  </svg>
)
