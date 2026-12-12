import { NavLink, Outlet } from 'react-router-dom'
import { ROUTES } from '../../shared/config/routes'
import { useSession } from '../../shared/state/authStore'
import './AppLayout.css'

// Minimal shell so every page renders. The real shared layout and navigation
// (header, notification bell, Premium badge) are built in card #44.

export function AppLayout() {
  const { isSignedIn } = useSession()

  return (
    <div className="app-layout">
      <header className="app-layout__header">
        <NavLink to={ROUTES.home} className="app-layout__brand">
          RoomScanner
        </NavLink>
        <nav className="app-layout__nav">
          <NavLink to={ROUTES.search}>Search</NavLink>
          <NavLink to={ROUTES.events}>Events</NavLink>
          <NavLink to={ROUTES.premium}>Premium</NavLink>
          {isSignedIn ? (
            <>
              <NavLink to={ROUTES.myBookings}>My bookings</NavLink>
              <NavLink to={ROUTES.notifications}>Notifications</NavLink>
              <NavLink to={ROUTES.profile}>Profile</NavLink>
            </>
          ) : (
            <NavLink to={ROUTES.login}>Sign in</NavLink>
          )}
        </nav>
      </header>
      <main className="app-layout__main">
        <Outlet />
      </main>
    </div>
  )
}
