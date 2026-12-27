import { Link } from 'react-router-dom'
import { ROUTES } from '../../../../shared/config/routes'
import { formatDateRange } from '../../../../shared/format/formatDate'
import { Button, ErrorBox, Panel } from '../../../../shared/ui'
import { RoomRow } from './RoomRow'

// Presentation only: the "Available rooms" panel, with the stay dates chosen in Search. It lists every room it is given: the Provider Portal has already
// kept only the rooms that match the search. `isFiltered`: the search had a keyword, a room type or a service.

export function RoomList({ rooms, status, errorMessage, hasSearch, checkIn, checkOut, isFiltered, onShowAll, onViewDetails, onRetry }) {
  // The page was opened from a link without a search: there are no dates to look for rooms.
  if (!hasSearch) {
    return (
      <Panel aria-label="Available rooms">
        <h2 className="mt-0 mb-3">Available rooms</h2>
        <Link to={ROUTES.search} className="font-semibold text-primary">Choose a city and dates in Search to see the rooms</Link>
      </Panel>
    )
  }

  return (
    <Panel aria-label="Available rooms">
      <div className="mb-5 flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1">
        <h2 className="m-0">Available rooms</h2>
        <p className="m-0 text-sm text-gray-600">{formatDateRange(checkIn, checkOut)}</p>
      </div>

      {isFiltered && (
        <p className="mt-0 mb-5 flex flex-wrap items-center gap-3 rounded-lg bg-gray-50 px-4 py-3 text-sm">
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
        <ul className="m-0 flex list-none flex-col divide-y divide-slate-200 p-0">
          {rooms.map((room) => (
            <RoomRow key={room.roomId} room={room} onViewDetails={onViewDetails} />
          ))}
        </ul>
      )}
    </Panel>
  )
}
