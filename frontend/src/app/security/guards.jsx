import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { ROUTES } from '../../shared/config/routes'
import { selectIsSignedIn, selectRole, useAuthStore } from '../../shared/state/authStore'
import { selectIsPremium, useMembershipStore } from '../../shared/state/membershipStore'

// Security config: client-side route guards. They only decide what is shown;
// the backend checks the token, the role and Premium on every request.

export function RequireSignedIn() {
  const isSignedIn = useAuthStore(selectIsSignedIn)
  const location = useLocation()
  if (!isSignedIn) return <Navigate to={ROUTES.login} replace state={{ from: location.pathname + location.search }} />
  return <Outlet />
}

export function RequireAdmin() {
  const role = useAuthStore(selectRole)
  if (role !== 'ADMIN') return <Navigate to={ROUTES.home} replace />
  return <Outlet />
}

export function RequirePremium() {
  const isPremium = useMembershipStore(selectIsPremium)
  if (!isPremium) return <Navigate to={ROUTES.premium} replace />
  return <Outlet />
}
