import { useParams } from 'react-router-dom'
import { BookingPanel } from '../modules/booking'
import { RoomDetails } from '../modules/room'

// Main content on the left, a side panel on the right; stacked below the md breakpoint.
const TWO_COLUMNS = 'grid items-start gap-6 md:grid-cols-[minmax(0,2fr)_minmax(16rem,1fr)]'

// Room details (wireframe §03): the Room module's details and the Booking module's panel side by side.
export function RoomDetailPage() {
  const { providerId, roomId } = useParams()
  return (
    <div className={TWO_COLUMNS}>
      <RoomDetails providerId={providerId} roomId={roomId} />
      <BookingPanel providerId={providerId} roomId={roomId} />
    </div>
  )
}
