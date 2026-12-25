import { Link, NavLink } from 'react-router-dom'
import { UserMenu } from '../../modules/auth'
import { MembershipBadge } from '../../modules/membership'
import { NotificationBell } from '../../modules/notification'
import { ROUTES } from '../../shared/config/routes'
import { useSession } from '../../shared/state/authStore'
import { BackLink, Label } from '../../shared/ui'

// The four headers of the wireframes (#44 §2.1). They only put module components together; no data logic here.

const navLink = ({ isActive }) => (isActive ? 'font-semibold text-primary' : 'text-gray-700')

const Bar = ({ children }) => (
  <header className="flex flex-wrap items-center gap-x-8 gap-y-2 border-b border-gray-200 px-4 py-3 md:px-6">
    <Link to={ROUTES.home} className="text-xl font-bold text-primary">RoomScanner</Link>
    {children}
  </header>
)

const CustomerTools = () => (
  <div className="ml-auto flex items-center gap-5">
    <MembershipBadge />
    <NotificationBell />
    <UserMenu />
  </div>
)

function MainHeader() {
  const { isSignedIn, role } = useSession()
  const isCustomer = isSignedIn && role === 'CUSTOMER'
  return (
    <Bar>
      {/* On a phone the links take their own line under the logo. */}
      <nav aria-label="Main" className="order-last flex w-full flex-wrap gap-x-4 gap-y-1 md:order-none md:w-auto">
        <NavLink to={ROUTES.search} className={navLink}>Search</NavLink>
        {isCustomer && <NavLink to={ROUTES.myBookings} className={navLink}>My bookings</NavLink>}
        {isCustomer && <NavLink to={ROUTES.reviews} className={navLink}>My reviews</NavLink>}
        <NavLink to={ROUTES.events} className={navLink}>Events</NavLink>
        {isCustomer && <NavLink to={ROUTES.profile} className={navLink}>Profile</NavLink>}
        {role === 'ADMIN' && <NavLink to={ROUTES.admin} className={navLink}>Admin</NavLink>}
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
    <div className="ml-auto"><UserMenu /></div>
  </Bar>
)

// `layout` and `back` come from the route's handle (routeConfig).
export function Header({ layout = 'main', back }) {
  if (layout === 'account') return <AccountHeader />
  if (layout === 'admin') return <AdminHeader />
  if (layout === 'task') return <TaskHeader back={back} />
  return <MainHeader />
}
