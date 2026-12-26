import { useSession } from '../../../shared/state/authStore'
import { selectIsPremium, useMembershipStore } from '../../../shared/state/membershipStore'

// Hook layer (FE-L03): who is looking at the home page, so it can speak to a guest and to a customer differently.
// Reads the shared session and membership only; the header's Premium badge is what loads the membership.
export function useHomeVisitor() {
  const { isSignedIn, role } = useSession()
  const isPremium = useMembershipStore(selectIsPremium)
  const isCustomer = isSignedIn && role === 'CUSTOMER'
  return { isGuest: !isSignedIn, isCustomer, isPremium: isCustomer && isPremium }
}
