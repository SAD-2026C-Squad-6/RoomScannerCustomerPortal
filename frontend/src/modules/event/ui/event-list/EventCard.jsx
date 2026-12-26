import { Link } from 'react-router-dom'
import { toEvent } from '../../../../shared/config/routes'
import { formatEventDates } from '../../../../shared/format/formatDate'
import { Label } from '../../../../shared/ui'
import { FavoriteButton } from '../event-parts/FavoriteButton'

// One event of the list (wireframe §09): dates, name, city and the favourite button. The name opens the details, which
// get the event and the list's filters (`listQuery`) along with the link.
// `favoriteActions` are the three reports of useFavorite; the list decides what they do.
// A cancelled event only comes back under Favorites; the customer can still remove it there.
export function EventCard({ event, cityName, listQuery, favoriteActions }) {
  return (
    <article className="flex w-full flex-col gap-2 rounded-lg border border-slate-300 bg-white p-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="m-0 text-sm text-gray-600">{formatEventDates(event.startsAt, event.endsAt, event.timeZone)}</p>
        {event.status === 'CANCELLED' && <Label tone="danger">Cancelled</Label>}
      </div>
      <h2 className="m-0 text-lg font-bold">
        <Link to={toEvent(event.eventId)} state={{ event, listQuery }} className="text-primary">{event.name}</Link>
      </h2>
      {cityName && <p className="m-0 text-sm text-gray-600">{cityName}</p>}
      <div className="mt-auto pt-2">
        <FavoriteButton event={event} {...favoriteActions} />
      </div>
    </article>
  )
}
