import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { formatDay } from '../../../shared/format/formatDate'
import { buttonClass, ErrorBox, Label } from '../../../shared/ui'
import { useMembership } from '../hooks/useMembership'

// UI layer (FE-L02), wireframe §04: the membership box on the profile page, next to the Profile module's form.
// Premium shows as the dark emerald card with gold, as Premium does everywhere; Standard is a plain card.
export function MembershipCard() {
  const { membership, status, reload } = useMembership()
  const isPremium = membership?.membershipTier === 'PREMIUM'
  const look = isPremium
    ? 'border-gold/60 bg-premium text-on-premium [--rs-heading:var(--rs-band-gold)]'
    : 'border-slate-200 bg-white'
  return (
    <aside aria-label="Membership" className={`flex flex-col gap-3 rounded-2xl border p-6 shadow-[0_1px_3px_rgb(0_0_0/0.05)] ${look}`}>
      <div className="flex items-center justify-between gap-3">
        <h2 className="m-0">Membership</h2>
        {membership && <Label tone={isPremium ? 'premium' : 'neutral'}>{isPremium ? 'Premium' : 'Standard'}</Label>}
      </div>
      {status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading…</p>}
      {status === 'error' && <ErrorBox message="Can't load your membership." onRetry={reload} />}
      {membership && (
        <p className="m-0">{isPremium ? `Valid until ${formatDay(membership.activeTo)}` : 'Free plan: search, book and review your stays.'}</p>
      )}
      {membership && !isPremium && (
        // The one thing to do here for a Standard member: a gold button, with what Premium adds.
        <div className="mt-1 flex flex-col items-start gap-3 rounded-xl border border-gold/50 bg-gold/10 p-4">
          <p className="m-0 text-sm">Premium adds regional events, and places to stay suggested for the ones you save.</p>
          <Link to={ROUTES.premium} className={buttonClass('primary')}>Upgrade to Premium</Link>
        </div>
      )}
    </aside>
  )
}
