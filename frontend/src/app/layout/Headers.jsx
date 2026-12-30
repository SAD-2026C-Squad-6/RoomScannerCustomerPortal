import { Link, NavLink } from 'react-router-dom'
import { UserMenu } from '../../modules/auth'
import { MembershipBadge } from '../../modules/membership'
import { NotificationBell } from '../../modules/notification'
import { ROUTES } from '../../shared/config/routes'
import { useSession } from '../../shared/state/authStore'
import { BackLink, BrandMark, Label } from '../../shared/ui'

// The four headers of the wireframes (#44 §2.1). They only put module components together; no data logic here.
// NavLink marks the open page with aria-current="page", which the gold underline in global.css follows.

const Bar = ({ children }) => (
  <header className="rs-header">
    <div className="rs-container flex min-h-16 flex-wrap items-center gap-x-6 gap-y-2 py-3 md:gap-x-10">
      <Link to={ROUTES.home} className="rs-logo">
        <BrandMark />
        <span className="rs-logo-text">RoomScanner</span>
      </Link>
      {children}
    </div>
  </header>
)

const Tools = ({ children }) => <div className="ml-auto flex items-center gap-4">{children}</div>

// On a phone the badge is left out, so the logo, the bell and the menu fit on one line (Premium is on the profile page).
const CustomerTools = () => (
  <Tools>
    <span className="hidden sm:inline-flex">
      <MembershipBadge />
    </span>
    <NotificationBell />
    <UserMenu />
  </Tools>
)

function MainHeader() {
  const { isSignedIn, role } = useSession()
  const isCustomer = isSignedIn && role === 'CUSTOMER'
  return (
    <Bar>
      {/* On a phone the links take one line under the logo, and slide sideways if they don't fit. */}
      <nav aria-label="Main" className="order-last -mx-1 flex w-full gap-x-7 overflow-x-auto px-1 whitespace-nowrap md:order-none md:mx-0 md:w-auto md:overflow-visible md:px-0">
        <NavLink to={ROUTES.search} className="rs-nav-link">Search</NavLink>
        {isCustomer && <NavLink to={ROUTES.myBookings} className="rs-nav-link">My bookings</NavLink>}
        {isCustomer && <NavLink to={ROUTES.reviews} className="rs-nav-link">My reviews</NavLink>}
        <NavLink to={ROUTES.events} className="rs-nav-link">Events</NavLink>
        {isCustomer && <NavLink to={ROUTES.profile} className="rs-nav-link">Profile</NavLink>}
        {role === 'ADMIN' && <NavLink to={ROUTES.admin} className="rs-nav-link">Admin</NavLink>}
      </nav>
      <CustomerTools />
    </Bar>
  )
}

const TaskHeader = ({ back }) => (
  <Bar>
    <BackLink {...back} />
    <CustomerTools />
  </Bar>
)

const AccountHeader = () => <Bar />

const AdminHeader = () => (
  <Bar>
    <Label>Admin Portal</Label>
    <Tools>
      <UserMenu />
    </Tools>
  </Bar>
)

// `layout` and `back` come from the route's handle (routeConfig).
export function Header({ layout = 'main', back }) {
  if (layout === 'account') return <AccountHeader />
  if (layout === 'admin') return <AdminHeader />
  if (layout === 'task') return <TaskHeader back={back} />
  return <MainHeader />
}
