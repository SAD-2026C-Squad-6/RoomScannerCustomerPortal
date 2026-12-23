import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { useUnreadCount } from '../hooks/useUnreadCount'

// The bell in the header with the number of unread notices; only for a signed-in customer.
export function NotificationBell() {
  const { isCustomer, unreadCount } = useUnreadCount()
  if (!isCustomer) return null
  return (
    <Link to={ROUTES.notifications} aria-label={`Notifications, ${unreadCount} unread`} className="relative text-xl">
      <span aria-hidden="true">🔔</span>
      {unreadCount > 0 && (
        <span aria-hidden="true" className="absolute -top-1 -right-2 rounded-full bg-danger px-1.5 text-xs font-semibold text-white">
          {unreadCount > 99 ? '99+' : unreadCount}
        </span>
      )}
    </Link>
  )
}
