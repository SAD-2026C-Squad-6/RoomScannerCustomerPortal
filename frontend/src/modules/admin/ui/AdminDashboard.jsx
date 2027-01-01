import { useRef, useState } from 'react'
import { byHand } from '../../../shared/http/session'
import { useAllCities } from '../../../shared/hooks/useAllCities'
import { Button, ErrorBox, PageHeader } from '../../../shared/ui'
import { useAdminEvents } from '../hooks/useAdminEvents'
import { AdminEventRow } from './admin-events/AdminEventRow'
import { EventEditor } from './admin-events/EventEditor'

// The Admin module's page component (#134, CP-EVENT-S01): create, edit and cancel regional events.
// The route lets only an admin in (RequireAdmin), and the backend checks the role again on every call.
export function AdminDashboard() {
  const list = useAdminEvents()
  const { cities, status: citiesStatus, cityOf } = useAllCities()
  const [editing, setEditing] = useState(null) // null: closed · 'new' · the event being edited
  const [notice, setNotice] = useState(null)
  const nameField = useRef(null)

  const open = (target) => {
    setNotice(null)
    // Edit again on the open event: the form stays as typed, and the focus brings it back into view.
    const isOpen = target !== 'new' && editing?.eventId === target.eventId && editing.version === target.version
    if (isOpen) nameField.current?.focus()
    else setEditing(target)
  }
  const saved = (event, isNew) => {
    setEditing(null)
    setNotice(isNew ? `"${event.name}" is published.` : `"${event.name}" is saved.`)
    if (isNew) list.reload()
    else list.replace(event)
  }
  const stale = (message) => {
    setEditing(null)
    setNotice(message)
    list.reload()
  }

  return (
    <section aria-label="Admin" className="flex flex-col gap-6">
      <PageHeader
        eyebrow="Admin"
        title="Regional events"
        description="Events Premium customers see and can save. Times are in each event's city."
        actions={editing === null && <Button onClick={() => open('new')}>New event</Button>}
      />
      {notice && <p role="status" className="m-0 rounded-xl bg-amber-50 p-3">{notice}</p>}
      {editing !== null && (
        <EventEditor
          key={editing === 'new' ? 'new' : `${editing.eventId}-${editing.version}`}
          event={editing === 'new' ? null : editing}
          cities={cities}
          citiesFailed={citiesStatus === 'error'}
          cityOf={cityOf}
          nameRef={nameField}
          onSaved={saved}
          onStale={stale}
          onClose={() => setEditing(null)}
        />
      )}
      {list.status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading events…</p>}
      {list.status === 'error' && <ErrorBox message={list.errorMessage} onRetry={list.reload} />}
      {list.status === 'success' && (
        <>
          {list.events.length === 0 && (
            <p className="m-0 rounded-2xl border border-dashed border-slate-300 p-6 text-center text-gray-600">
              No upcoming events. Create the first one.
            </p>
          )}
          <ul aria-label="Events" className="m-0 flex list-none flex-col gap-3 p-0">
            {list.events.map((event) => (
              <li key={event.eventId} className="flex">
                <AdminEventRow
                  event={event}
                  cityName={cityOf(event.cityId)?.name}
                  onEdit={open}
                  onCancelled={(cancelled) => {
                    list.replace(cancelled)
                    setNotice(`"${cancelled.name}" is cancelled.`)
                  }}
                  onStale={stale}
                />
              </li>
            ))}
          </ul>
          {list.errorMessage && <p role="alert" className="m-0 text-center text-danger">{list.errorMessage}</p>}
          {list.hasMore && (
            <Button variant="secondary" className="self-center" onClick={byHand(list.loadMore)} disabled={list.isLoadingMore}>
              {list.isLoadingMore ? 'Loading more events…' : 'Load more'}
            </Button>
          )}
        </>
      )}
    </section>
  )
}
