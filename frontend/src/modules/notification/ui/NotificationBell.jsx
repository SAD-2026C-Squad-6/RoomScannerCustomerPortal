import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { useUnreadCount } from '../hooks/useUnreadCount'

// The bell in the header with the number of unread notices; only for a signed-in customer.
export function NotificationBell() {
  const { isCustomer, unreadCount } = useUnreadCount()
  if (!isCustomer) return null
  return (
    <Link to={ROUTES.notifications} aria-label={`Notifications, ${unreadCount} unread`} className="rs-icon-button relative">
      <svg width="18" height="18" viewBox="0 0 18 18" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinejoin="round">
        <path d="M4.5 12.5V8a4.5 4.5 0 0 1 9 0v4.5l1.5 1.5H3z" />
        <path d="M7.3 15.5a1.8 1.8 0 0 0 3.4 0" strokeLinecap="round" />
      </svg>
      {unreadCount > 0 && (
        <span aria-hidden="true" className="absolute -top-1 -right-1 min-w-5 rounded-full bg-danger px-1.5 text-center text-xs leading-5 font-semibold text-white">
          {unreadCount > 99 ? '99+' : unreadCount}
        </span>
      )}
    </Link>
  )
}
