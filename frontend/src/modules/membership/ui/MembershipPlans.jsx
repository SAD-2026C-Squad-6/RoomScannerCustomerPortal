import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { formatDay } from '../../../shared/format/formatDate'
import { ErrorBox } from '../../../shared/ui'
import { useMembership } from '../hooks/useMembership'
import { PREMIUM_PLAN } from '../premiumPlan'
import { PlanCard } from './PlanCard'

// UI layer (FE-L02), wireframe §10 frames 1, 3 and 5: Standard and Premium side by side.
// A guest sees the plans too; the checkout page then asks to sign in.

const STANDARD_FEATURES = ['Search hotels and compare real prices', 'Book and pay online', 'Review your stays']
const PREMIUM_FEATURES = ['Everything in Standard', 'Regional events in every city', 'Save events and get places to stay 2 months before']
const BUY = 'self-start rounded-md bg-primary px-5 py-2.5 font-semibold text-white'

export function MembershipPlans() {
  const { membership, status, reload } = useMembership()
  const isPremium = membership?.membershipTier === 'PREMIUM'
  const hasExpired = membership && !isPremium && membership.activeTo
  const canBuy = status === 'guest' || (membership && !isPremium)

  return (
    <section className="mx-auto flex max-w-4xl flex-col gap-5">
      <h1 className="m-0">RoomScanner Premium</h1>
      {status === 'loading' && <p role="status">Loading your membership…</p>}
      {status === 'error' && <ErrorBox message="Can't load your membership." onRetry={reload} />}
      {isPremium && (
        <p role="status" className="m-0 rounded-md bg-green-100 p-3 text-green-800">
          Your Premium is active until {formatDay(membership.activeTo)}
        </p>
      )}
      <div className="grid gap-5 md:grid-cols-2">
        <PlanCard name="Standard" price="Free" features={STANDARD_FEATURES} isCurrent={Boolean(membership) && !isPremium} />
        <PlanCard name="Premium" price={PREMIUM_PLAN.priceLabel} features={PREMIUM_FEATURES} isCurrent={isPremium}>
          {hasExpired && <p className="m-0 font-semibold text-danger">Expired on {formatDay(membership.activeTo)}</p>}
          {canBuy && <Link to={ROUTES.premiumCheckout} className={BUY}>{hasExpired ? 'Buy Premium again' : 'Buy Premium'}</Link>}
        </PlanCard>
      </div>
    </section>
  )
}
