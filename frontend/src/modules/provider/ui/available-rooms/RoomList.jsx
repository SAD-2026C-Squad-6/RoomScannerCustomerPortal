import { Link } from 'react-router-dom'
import { ROUTES } from '../../../../shared/config/routes'
import { formatDateRange } from '../../../../shared/format/formatDate'
import { Button } from '../../../../shared/ui'
import { ErrorBox } from '../common/ErrorBox'
import { RoomRow } from './RoomRow'

// Presentation only: the "Available rooms" box, with the stay dates chosen in Search. It lists every room it is given: the Provider Portal has already
// kept only the rooms that match the search. `isFiltered`: the search had a keyword, a room type or a service.

export function RoomList({ rooms, status, errorMessage, hasSearch, checkIn, checkOut, isFiltered, onShowAll, onViewDetails, onRetry }) {
  // The page was opened from a link without a search: there are no dates to look for rooms.
  if (!hasSearch) {
    return (
      <section aria-label="Available rooms" className="rounded-lg border border-slate-300 bg-white p-5">
        <h2 className="mt-0 mb-3">Available rooms</h2>
        <Link to={ROUTES.search} className="font-semibold text-primary">Choose a city and dates in Search to see the rooms</Link>
      </section>
    )
  }

  return (
    <section aria-label="Available rooms" className="rounded-lg border border-slate-300 bg-white p-5">
      <h2 className="m-0">Available rooms</h2>
      <p className="mt-1 mb-3 text-sm text-gray-600">{formatDateRange(checkIn, checkOut)}</p>

      {isFiltered && (
        <p className="mt-0 mb-3 flex flex-wrap items-center gap-3 text-sm">
          Showing rooms that match your search.
          <Button variant="secondary" size="sm" onClick={onShowAll}>Show all rooms</Button>
        </p>
      )}

      {status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading rooms…</p>}
      {status === 'error' && <ErrorBox message={errorMessage} onRetry={onRetry} />}
      {status === 'success' && rooms.length === 0 && (
        <p className="m-0 rounded-md border border-dashed border-slate-300 p-4 text-center text-sm text-gray-600">
          No rooms available for your dates.
        </p>
      )}
      {status === 'success' && rooms.length > 0 && (
        <ul className="m-0 flex list-none flex-col gap-2 p-0">
          {rooms.map((room) => (
            <RoomRow key={room.roomId} room={room} onViewDetails={onViewDetails} />
          ))}
        </ul>
      )}
    </section>
  )
}
