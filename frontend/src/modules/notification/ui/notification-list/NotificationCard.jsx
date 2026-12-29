import { Link } from 'react-router-dom'
import { ROUTES } from '../../../../shared/config/routes'
import { formatTimeAgo } from '../../../../shared/format/formatDate'
import { Button } from '../../../../shared/ui'
import { useMarkAsRead } from '../../hooks/useMarkAsRead'
import { EventSuggestion } from '../notification-parts/EventSuggestion'

// What each kind of notice is called and where its link goes. An event notice has its link in EventSuggestion.
// A kind that is not here (added to the backend later) shows its title and text only.
const KINDS = {
  BOOKING: { label: 'Booking', link: { to: ROUTES.myBookings, text: 'View my bookings' } },
  EVENT: { label: 'Event' },
  SUBSCRIPTION: { label: 'Membership', link: { to: ROUTES.premium, text: 'View Premium' } },
}

// One notice of the inbox (wireframe §05), with its own "Mark as read" button and error message.
// `city` and `isCityLoading` are for the date of an event notice. onGone(): the notice is not there any more.
// The card looks like Panel, but a read notice has the soft ivory background instead of white.
export function NotificationCard({ notification, city, isCityLoading, onGone }) {
  const { markAsRead, isSaving, errorMessage } = useMarkAsRead({ onGone })
  const { notificationId, kind, title, body, createdAt, readAt, event, suggestions } = notification
  const isUnread = readAt == null
  const { label, link } = KINDS[kind] ?? {}

  return (
    <article
      className={`flex flex-col gap-2 rounded-2xl border border-slate-200 p-5 ${isUnread ? 'bg-white shadow-[0_1px_3px_rgb(0_0_0/0.05)]' : 'bg-slate-100 text-gray-600'}`}
    >
      <div className="flex min-h-8 items-center justify-between gap-3">
        <p className="m-0 flex items-center gap-2 text-sm text-gray-600">
          {isUnread && (
            <span className="size-2 shrink-0 rounded-full bg-primary">
              <span className="sr-only">Unread</span>
            </span>
          )}
          {[label, formatTimeAgo(createdAt)].filter(Boolean).join(' · ')}
        </p>
        {isUnread ? (
          <Button
            variant="secondary"
            size="sm"
            className="shrink-0"
            onClick={() => markAsRead(notificationId)}
            disabled={isSaving}
            aria-label={`Mark as read: ${title}`}
          >
            Mark as read
          </Button>
        ) : (
          <span className="text-sm">Read</span>
        )}
      </div>
      {errorMessage && <p role="alert" className="m-0 text-sm text-danger">{errorMessage}</p>}
      <h2 className="m-0 text-lg font-bold">{title}</h2>
      <p className="m-0">{body}</p>
      {event && <EventSuggestion event={event} suggestions={suggestions} city={city} isCityLoading={isCityLoading} />}
      {link && <Link to={link.to} className="self-start text-sm font-semibold text-primary underline decoration-gold/70 underline-offset-4 hover:decoration-primary">{link.text}</Link>}
    </article>
  )
}
