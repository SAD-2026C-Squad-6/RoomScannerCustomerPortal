import { Outlet, useMatches } from 'react-router-dom'
import { SignOutStatus } from '../../modules/auth'
import { ProfileSummary } from '../../modules/profile'
import { useAuthStore } from '../../shared/state/authStore'
import { Header } from './Headers'

// App shell (FE-L01): the header for the kind of page, and the page in <Outlet />.
export function AppLayout() {
  const handle = useMatches().findLast((match) => match.handle)?.handle
  const isSigningOut = useAuthStore((state) => state.signOut !== null)

  return (
    <div>
      <ProfileSummary />
      {isSigningOut ? <Header layout="account" /> : <Header {...handle} />}
      <main className="p-4 md:p-6">
        {isSigningOut && <SignOutStatus />}
        {/* Hidden, not removed: after "Sign out and continue" the Google page still needs its ticket. */}
        <div hidden={isSigningOut}>
          <Outlet />
        </div>
      </main>
    </div>
  )
}
