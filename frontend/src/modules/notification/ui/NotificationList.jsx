import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { useAllCities } from '../../../shared/hooks/useAllCities'
import { byHand } from '../../../shared/http/session'
import { Button, ErrorBox, PageHeader } from '../../../shared/ui'
import { useNotifications } from '../hooks/useNotifications'
import { NotificationCard } from './notification-list/NotificationCard'

// The notifications inbox (wireframe §05): All / Unread and the notices, newest first.
// This component calls the hooks and puts the parts together. The view is in the page's link (?view=unread).
// onSync(signal): see useNotifications.

const EMPTY = {
  all: 'You have no notifications yet.',
  unread: 'No unread notifications.',
}

export function NotificationList({ onSync }) {
  const [params, setParams] = useSearchParams()
  const view = params.get('view') === 'unread' ? 'unread' : 'all'
  const inbox = useNotifications({ view, onSync })
  const { cityOf, status: citiesStatus } = useAllCities() // an event notice only has a cityId
  const [isNoticeGone, setIsNoticeGone] = useState(false) // e.g. an event notice after Premium has ended

  // `replace`: the browser's Back leaves the page, not one view at a time.
  const showView = (next) => {
    setIsNoticeGone(false)
    setParams(next === 'unread' ? { view: 'unread' } : {}, { replace: true })
  }
  const handleGone = () => {
    setIsNoticeGone(true)
    inbox.reload()
  }

  return (
    <section aria-label="Notifications" className="mx-auto flex max-w-3xl flex-col gap-5">
      <PageHeader
        eyebrow="Account"
        title="Notifications"
        description="Your bookings, saved events and membership."
        actions={
          <div role="group" aria-label="Show" className="flex gap-2">
            <Button variant={view === 'all' ? 'primary' : 'secondary'} aria-pressed={view === 'all'} onClick={() => showView('all')}>
              All
            </Button>
            <Button variant={view === 'unread' ? 'primary' : 'secondary'} aria-pressed={view === 'unread'} onClick={() => showView('unread')}>
              Unread
            </Button>
          </div>
        }
      />

      {isNoticeGone && (
        <p role="alert" className="m-0 rounded-xl bg-amber-100 p-3 text-amber-800">This notification is no longer available.</p>
      )}
      {inbox.status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading notifications…</p>}
      {inbox.status === 'error' && <ErrorBox message={inbox.errorMessage} onRetry={inbox.reload} />}
      {inbox.status === 'success' && (
        <>
          {inbox.notifications.length === 0 && !inbox.hasMore && (
            <p className="m-0 rounded-2xl border border-dashed border-slate-300 p-6 text-center text-gray-600">{EMPTY[view]}</p>
          )}
          <ul className="m-0 flex list-none flex-col gap-4 p-0">
            {inbox.notifications.map((notification) => (
              <li key={notification.notificationId}>
                <NotificationCard
                  notification={notification}
                  city={cityOf(notification.event?.cityId)}
                  isCityLoading={citiesStatus === 'loading'}
                  onGone={handleGone}
                />
              </li>
            ))}
          </ul>
          {inbox.errorMessage && <p role="alert" className="m-0 text-center text-danger">{inbox.errorMessage}</p>}
          {inbox.hasMore && (
            <Button variant="secondary" className="self-center" onClick={byHand(inbox.loadMore)} disabled={inbox.isLoadingMore}>
              {inbox.isLoadingMore ? 'Loading more notifications…' : 'Load more'}
            </Button>
          )}
        </>
      )}
    </section>
  )
}
