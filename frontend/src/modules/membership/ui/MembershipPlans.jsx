import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { formatDay } from '../../../shared/format/formatDate'
import { buttonClass, ErrorBox, PageHeader } from '../../../shared/ui'
import { useMembership } from '../hooks/useMembership'
import { PREMIUM_PLAN } from '../premiumPlan'
import { PlanCard } from './PlanCard'

// UI layer (FE-L02), wireframe §10 frames 1, 3 and 5: Standard and Premium side by side.
// A guest sees the plans too; the checkout page then asks to sign in.

const STANDARD_FEATURES = ['Search hotels and compare real prices', 'Book and pay online', 'Review your stays']
const PREMIUM_FEATURES = ['Everything in Standard', 'Regional events in every city', 'Save events and get places to stay 2 months before']
const BUY = `${buttonClass()} self-start`

export function MembershipPlans() {
  const { membership, status, reload } = useMembership()
  const isPremium = membership?.membershipTier === 'PREMIUM'
  const hasExpired = membership && !isPremium && membership.activeTo
  const canBuy = status === 'guest' || (membership && !isPremium)

  return (
    <section className="mx-auto flex max-w-4xl flex-col gap-6">
      <PageHeader
        eyebrow="Membership"
        title="RoomScanner Premium"
        description="Search and book for free. Premium adds regional events and places to stay near them."
      />
      {status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading your membership…</p>}
      {status === 'error' && <ErrorBox message="Can't load your membership." onRetry={reload} />}
      {isPremium && (
        <p role="status" className="m-0 rounded-xl bg-green-100 px-4 py-3 text-green-800">
          Your Premium is active until {formatDay(membership.activeTo)}
        </p>
      )}
      <div className="grid items-stretch gap-6 md:grid-cols-2">
        <PlanCard name="Standard" price="Free" features={STANDARD_FEATURES} isCurrent={Boolean(membership) && !isPremium} />
        <PlanCard name="Premium" tone="premium" price={PREMIUM_PLAN.priceLabel} features={PREMIUM_FEATURES} isCurrent={isPremium}>
          {hasExpired && <p className="m-0 self-start rounded-full bg-red-50 px-3 py-1 text-sm font-semibold text-danger">Expired on {formatDay(membership.activeTo)}</p>}
          {canBuy && <Link to={ROUTES.premiumCheckout} className={BUY}>{hasExpired ? 'Buy Premium again' : 'Buy Premium'}</Link>}
        </PlanCard>
      </div>
    </section>
  )
}
