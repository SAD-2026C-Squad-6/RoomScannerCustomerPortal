import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { formatDay } from '../../../shared/format/formatDate'
import { ErrorBox } from '../../../shared/ui'
import { useMembership } from '../hooks/useMembership'

// UI layer (FE-L02), wireframe §04: the membership box on the profile page, next to the Profile module's form.
export function MembershipCard() {
  const { membership, status, reload } = useMembership()
  const isPremium = membership?.membershipTier === 'PREMIUM'
  return (
    <aside aria-label="Membership" className="rounded-lg border border-slate-300 bg-white p-5">
      <h2>Membership</h2>
      {status === 'loading' && <p role="status">Loading…</p>}
      {status === 'error' && <ErrorBox message="Can't load your membership." onRetry={reload} />}
      {membership && <p>{isPremium ? `Premium, valid until ${formatDay(membership.activeTo)}` : 'Standard'}</p>}
      {membership && !isPremium && <Link to={ROUTES.premium} className="font-semibold text-primary">Upgrade to Premium</Link>}
    </aside>
  )
}
