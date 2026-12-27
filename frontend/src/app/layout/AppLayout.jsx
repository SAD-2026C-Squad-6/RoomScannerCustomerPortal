import { Outlet, ScrollRestoration, useLocation, useMatches } from 'react-router-dom'
import { SignOutStatus } from '../../modules/auth'
import { useReloadMembership } from '../../modules/membership'
import { NotificationToasts } from '../../modules/notification'
import { ProfileSummary } from '../../modules/profile'
import { useAuthStore } from '../../shared/state/authStore'
import { BrandMark } from '../../shared/ui'
import { Header } from './Headers'

// App shell (FE-L01): the header for the kind of page, and the page in <Outlet />.
export function AppLayout() {
  const handle = useMatches().findLast((match) => match.handle)?.handle
  const isSigningOut = useAuthStore((state) => state.signOut !== null)
  const { pathname } = useLocation()
  const reloadMembership = useReloadMembership() // a module can't import another one, so the layout connects them

  return (
    <div className="flex min-h-screen flex-col">
      <ProfileSummary />
      {isSigningOut ? <Header layout="account" /> : <Header {...handle} />}
      <main className="rs-container flex-1 py-8 md:py-12">
        {isSigningOut && <SignOutStatus />}
        {/* Hidden, not removed: after "Sign out and continue" the Google page still needs its ticket. */}
        <div hidden={isSigningOut}>
          {/* Keyed by the path: each new page fades in, instead of the old one being swapped out in a jump. */}
          <div key={pathname} className="rs-page-enter">
            <Outlet />
          </div>
        </div>
      </main>
      <footer className="rs-footer">
        <div className="rs-container flex flex-wrap items-center justify-between gap-3 py-6">
          <span className="rs-logo text-sm">
            <BrandMark size={20} />
            <span className="rs-logo-text">RoomScanner</span>
          </span>
          <span>Find a room, book it, and enjoy your stay.</span>
        </div>
      </footer>
      {/* Not while signing out: that also closes the live connection. */}
      {!isSigningOut && <NotificationToasts onSync={reloadMembership} />}
      {/* A new page starts at the top; Back returns to where the customer was. */}
      <ScrollRestoration />
    </div>
  )
}
