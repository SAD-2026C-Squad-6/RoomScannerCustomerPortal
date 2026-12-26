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
    <div className="rs-container flex min-h-16 flex-wrap items-center gap-x-10 gap-y-2 py-3">
      <Link to={ROUTES.home} className="rs-logo">
        <BrandMark />
        <span className="rs-logo-text">RoomScanner</span>
      </Link>
      {children}
    </div>
  </header>
)

const Tools = ({ children }) => <div className="ml-auto flex items-center gap-4">{children}</div>

const CustomerTools = () => (
  <Tools>
    <MembershipBadge />
    <NotificationBell />
    <UserMenu />
  </Tools>
)

function MainHeader() {
  const { isSignedIn, role } = useSession()
  const isCustomer = isSignedIn && role === 'CUSTOMER'
  return (
    <Bar>
      {/* On a phone the links take their own line under the logo. */}
      <nav aria-label="Main" className="order-last flex w-full flex-wrap gap-x-7 gap-y-1 md:order-none md:w-auto">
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
