import { formatEventDates } from '../../../../shared/format/formatDate'
import { Button, Label } from '../../../../shared/ui'
import { useCancelEvent } from '../../hooks/useCancelEvent'

// UI layer (FE-L02): one event in the admin list: name, city, dates in the city, status, Edit and Cancel.
export function AdminEventRow({ event, cityName, onEdit, onCancelled, onStale }) {
  const cancel = useCancelEvent(event, { onCancelled, onStale })
  const isCancelled = event.status === 'CANCELLED'

  return (
    <article aria-label={event.name} className="flex w-full flex-col gap-3 rounded-2xl border border-slate-200 bg-white p-5 lg:flex-row lg:items-center lg:justify-between">
      <div className="flex flex-col gap-1">
        <div className="flex flex-wrap items-center gap-2">
          <h3 className="m-0 text-lg">{event.name}</h3>
          <Label tone={isCancelled ? 'danger' : 'success'}>{isCancelled ? 'Cancelled' : 'Published'}</Label>
        </div>
        <p className="m-0 text-sm text-gray-600">
          {formatEventDates(event.startsAt, event.endsAt, event.timeZone)} · {cityName ?? event.cityId} · {event.location}
        </p>
      </div>
      {!isCancelled && (
        <div className="flex flex-col gap-2 lg:items-end">
          {cancel.isAsking ? (
            <div role="group" aria-label="Cancel this event?" className="flex flex-wrap items-center gap-2">
              <span className="text-sm">Cancel it? Favourites stay, and no more reminders go out.</span>
              <Button variant="danger" size="sm" onClick={cancel.confirm} disabled={cancel.isCancelling}>
                {cancel.isCancelling ? 'Cancelling…' : 'Yes, cancel event'}
              </Button>
              <Button variant="secondary" size="sm" onClick={cancel.keep} disabled={cancel.isCancelling}>Keep it</Button>
            </div>
          ) : (
            <div className="flex gap-2">
              <Button variant="secondary" size="sm" onClick={() => onEdit(event)}>Edit</Button>
              <Button variant="secondary" size="sm" onClick={cancel.ask}>Cancel event</Button>
            </div>
          )}
          {cancel.errorMessage && <p role="alert" className="m-0 text-sm text-danger">{cancel.errorMessage}</p>}
        </div>
      )}
    </article>
  )
}
