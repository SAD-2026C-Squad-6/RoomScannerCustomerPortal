import { Link, useLocation, useSearchParams } from 'react-router-dom'
import { ROUTES, toProvider } from '../../../shared/config/routes'
import { ErrorBox } from '../../../shared/ui'
import { useRoomDetails } from '../hooks/useRoomDetails'
import { RoomGallery } from './room-gallery/RoomGallery'
import { RoomInfo } from './room-info/RoomInfo'

// The room page (wireframe): the room on the left, the booking panel on the right; one under the other on a phone.
// This component loads the room and puts the parts together.
//
// The panel belongs to the Booking module, which this module never imports. The page passes a function that draws it,
// and it is called once the room is loaded: renderBookingPanel({ room, cityId, checkIn, checkOut }).

const TWO_COLUMNS = 'grid items-start gap-6 md:grid-cols-[minmax(0,2fr)_minmax(16rem,1fr)]'

export function RoomDetails({ providerId, roomId, renderBookingPanel }) {
  // Sent by the provider page: { name, logoUrl, subtitle, searchQuery }. Empty when the link was opened from somewhere else.
  const { state: provider } = useLocation()
  // The search in the link: ?cityId=…&checkIn=…&checkOut=…&amenities=…
  const [search] = useSearchParams()
  const hasSearch = ['cityId', 'checkIn', 'checkOut'].every((field) => search.has(field))
  const { room, status, errorMessage, reload } = useRoomDetails(providerId, roomId, hasSearch ? search.toString() : null)

  return (
    <section aria-label="Room details" className="flex flex-col gap-4">
      <Link to={`${toProvider(providerId)}?${search}`} state={provider} className="text-sm font-semibold text-primary">
        ← Back to Provider
      </Link>

      {!hasSearch && (
        <Link to={ROUTES.search} className="font-semibold text-primary">Choose a city and dates in Search to see this room</Link>
      )}
      {hasSearch && status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading room…</p>}
      {status === 'error' && <ErrorBox message={errorMessage} onRetry={reload} />}
      {status === 'success' && !room && (
        <p className="m-0 rounded-md border border-dashed border-slate-300 p-4 text-center text-gray-600">
          This room is not available for your dates.
        </p>
      )}

      {room && (
        <div className={TWO_COLUMNS}>
          <div className="flex flex-col gap-5 rounded-lg border border-slate-300 bg-white p-5">
            <RoomGallery images={room.images} roomName={room.name} />
            <RoomInfo room={room} providerLine={[provider?.name, provider?.subtitle].filter(Boolean).join(' · ')} />
          </div>
          {renderBookingPanel({ room, cityId: search.get('cityId'), checkIn: search.get('checkIn'), checkOut: search.get('checkOut') })}
        </div>
      )}
    </section>
  )
}
