import { NavLink, Outlet } from 'react-router-dom'
import { ROUTES, toRoom } from '../../shared/config/routes'
import { useSession } from '../../shared/state/authStore'

// Minimal shell so every page renders. The real shared layout and navigation
// (header, notification bell, Premium badge) are built in card #44.

// Nav link: grey, or blue and bold on the current page (NavLink passes isActive).
const navLink = ({ isActive }) => (isActive ? 'font-semibold text-primary' : 'text-gray-700')

export function AppLayout() {
  const { isSignedIn } = useSession()

  return (
    <div>
      <header className="flex items-center gap-8 border-b border-gray-200 px-6 py-3">
        <NavLink to={ROUTES.home} className="text-xl font-bold text-primary">
          RoomScanner
        </NavLink>
        <nav className="flex gap-4">
          <NavLink to={ROUTES.search} className={navLink}>Search</NavLink>
          <NavLink to={ROUTES.events} className={navLink}>Events</NavLink>
          <NavLink to={ROUTES.premium} className={navLink}>Premium</NavLink>
          {isSignedIn ? (
            <>
              {/* TEMPORARY test links for card #45 (remove when the real layout and room flow exist). */}
              <NavLink to={toRoom('mock-harborview-hostel', 'mock-hv-twin')} className={navLink}>Room &amp; booking (test)</NavLink>
              {/* TEMPORARY test links for card #45 (remove when the real layout and room flow exist). */}
              
              <NavLink to={ROUTES.myBookings} className={navLink}>My bookings</NavLink>
              <NavLink to={ROUTES.notifications} className={navLink}>Notifications</NavLink>
              <NavLink to={ROUTES.profile} className={navLink}>Profile</NavLink>
            </>
          ) : (
            <NavLink to={ROUTES.login} className={navLink}>Sign in</NavLink>
          )}
        </nav>
      </header>
      <main className="p-6">
        <Outlet />
      </main>
    </div>
  )
}
