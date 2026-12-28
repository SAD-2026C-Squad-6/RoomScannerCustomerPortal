import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { ROUTES } from '../../shared/config/routes'
import { restoreSession } from '../../shared/http/session'
import { useAuthStore, useSession } from '../../shared/state/authStore'
import { ErrorBox } from '../../shared/ui'

// Security config: client-side route guards. They only decide what is shown;
// the backend checks the token, the role and Premium on every request.

export function RequireSignedIn() {
  const { isSignedIn } = useSession()
  const restoring = useAuthStore((state) => state.restoring)
  const location = useLocation()
  if (isSignedIn) return <Outlet />
  // After a reload (or the way back from Stripe) the session comes from the cookie first.
  if (restoring === 'pending') return <p role="status">Restoring your session…</p>
  if (restoring === 'failed') return <ErrorBox message="Can't check your session right now." onRetry={restoreSession} />
  return <Navigate to={ROUTES.login} replace state={{ from: location.pathname + location.search }} />
}

export function RequireAdmin() {
  const { role } = useSession()
  if (role !== 'ADMIN') return <Navigate to={ROUTES.home} replace />
  return <Outlet />
}
