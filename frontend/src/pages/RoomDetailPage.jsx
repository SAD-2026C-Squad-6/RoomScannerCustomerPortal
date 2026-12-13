import { useParams } from 'react-router-dom'
import { BookingPanel } from '../modules/booking'
import { RoomDetails } from '../modules/room'

// Main content on the left, a side panel on the right; stacked below the md breakpoint.
const TWO_COLUMNS = 'grid items-start gap-6 md:grid-cols-[minmax(0,2fr)_minmax(16rem,1fr)]'

// TEMPORARY (card #45): stand-ins for what the Room module will provide once it is built.
//  • the big outlined box marks where the room's gallery and details go (wireframe, left column);
//  • the price below lets the booking panel show its estimate. The Room module will supply the real price
//    (and the rooms left) for the room in the URL; then pass them to <BookingPanel pricePerNight maxRooms />.
const TEMP_PRICE_PER_NIGHT = { amount: 12000, currency: 'AUD' }

// Room detail (wireframe §03): the Room module's details and the Booking module's panel side by side.
export function RoomDetailPage() {
  const { providerId, roomId } = useParams()
  return (
    <div className={TWO_COLUMNS}>
      <div className="min-h-96 rounded-lg border-4 border-dashed border-slate-400 p-6">
        <p className="mt-0 text-xl font-bold text-slate-500">Room detail here</p>
        <RoomDetails providerId={providerId} roomId={roomId} />
      </div>
      <BookingPanel providerId={providerId} roomId={roomId} pricePerNight={TEMP_PRICE_PER_NIGHT} />
    </div>
  )
}
