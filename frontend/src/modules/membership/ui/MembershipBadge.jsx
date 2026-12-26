import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { selectIsPremium, useMembershipStore } from '../../../shared/state/membershipStore'
import { Label } from '../../../shared/ui'
import { useMembership } from '../hooks/useMembership'

// [Premium] or [Standard] in the header (wireframe §09); nothing until it is known. It is on every page, so this is
// also what loads the membership after sign in and on app start.
export function MembershipBadge() {
  const { status } = useMembership()
  const isPremium = useMembershipStore(selectIsPremium) // from the store: it also changes after a purchase
  if (status !== 'success') return null
  return (
    <Link to={ROUTES.premium} aria-label={`Membership: ${isPremium ? 'Premium' : 'Standard'}`}>
      <Label tone={isPremium ? 'premium' : 'neutral'}>{isPremium ? 'Premium' : 'Standard'}</Label>
    </Link>
  )
}
