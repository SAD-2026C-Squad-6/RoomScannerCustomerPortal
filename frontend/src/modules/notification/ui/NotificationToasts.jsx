import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { useAllCities } from '../../../shared/hooks/useAllCities'
import { useLiveNotifications } from '../hooks/useLiveNotifications'
import { EventSuggestion } from './notification-parts/EventSuggestion'
import { NOTICE_KINDS } from './notification-parts/noticeKinds'

// Live notices at the top right (wireframe §09). The layout shows this component once: it also keeps the live connection.
// A toast never marks its notice as read, not even when the customer closes it or follows its link.
// onSync(signal): see useLiveNotifications.
export function NotificationToasts({ onSync }) {
  const { toasts, closeToast } = useLiveNotifications({ onSync })
  return (
    // Always on the page, also when empty: a screen reader only announces what is added to a list it already knows.
    // On a phone only the newest one shows: more would cover the page. The bell counts them all.
    // The empty space around the toasts lets clicks through to the page. z-20: above the z-10 windows.
    <ul
      aria-live="polite"
      aria-label="New notifications"
      className="pointer-events-none fixed top-20 right-2 z-20 m-0 flex max-h-[calc(100vh-6rem)] w-[min(24rem,calc(100vw-1rem))] list-none flex-col gap-3 overflow-y-auto p-2 max-md:[&>li:not(:first-child)]:hidden"
    >
      {toasts.map((notification) => (
        <Toast key={notification.notificationId} notification={notification} onClose={closeToast} />
      ))}
    </ul>
  )
}

const SHOWN_FOR_MS = 8000

function Toast({ notification, onClose }) {
  const { notificationId, kind, title, body, event } = notification
  const { label, link } = NOTICE_KINDS[kind] ?? {}
  const [isHovered, setIsHovered] = useState(false)
  const [hasFocus, setHasFocus] = useState(false)
  const isInUse = isHovered || hasFocus

  // Closes by itself. While the customer points at it or tabs through it, it stays; after that, the 8 seconds start again.
  useEffect(() => {
    if (isInUse) return undefined
    const timer = setTimeout(() => onClose(notificationId), SHOWN_FOR_MS)
    return () => clearTimeout(timer)
  }, [isInUse, notificationId, onClose])

  const close = () => onClose(notificationId)

  return (
    <li
      className="rs-page-enter pointer-events-auto flex shrink-0 flex-col gap-2 rounded-2xl border border-slate-200 bg-white p-4 shadow-lg"
      onMouseEnter={() => setIsHovered(true)}
      onMouseLeave={() => setIsHovered(false)}
      onFocus={() => setHasFocus(true)}
      onBlur={() => setHasFocus(false)}
    >
      <div className="flex items-center justify-between gap-3">
        <p className="m-0 text-sm text-gray-600">{label ?? 'Notification'}</p>
        <button
          type="button"
          onClick={close}
          aria-label={`Close: ${title}`}
          className="cursor-pointer rounded border-0 bg-transparent px-2 py-1 text-sm font-semibold text-primary"
        >
          Close
        </button>
      </div>
      <p className="m-0 text-lg font-bold">{title}</p>
      <p className="m-0">{body}</p>
      {event && <ToastEvent notification={notification} onFollow={close} />}
      {link && (
        <Link to={link.to} onClick={close} className="self-start text-sm font-semibold text-primary">
          {link.text}
        </Link>
      )}
    </li>
  )
}

// Its own component, so the cities are only loaded when there is an event to show.
function ToastEvent({ notification: { event, suggestions }, onFollow }) {
  const { cityOf, status } = useAllCities()
  return (
    <EventSuggestion
      event={event}
      suggestions={suggestions}
      city={cityOf(event.cityId)}
      isCityLoading={status === 'loading'}
      onFollow={onFollow}
    />
  )
}
