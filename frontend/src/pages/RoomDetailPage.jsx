import { useParams } from 'react-router-dom'
import { BookingPanel } from '../modules/booking'
import { RoomDetails } from '../modules/room'
import './TwoColumnPage.css'

// Room details (wireframe §03): the Room module's details and the Booking module's panel side by side.
export function RoomDetailPage() {
  const { providerId, roomId } = useParams()
  return (
    <div className="two-column-page">
      <RoomDetails providerId={providerId} roomId={roomId} />
      <BookingPanel providerId={providerId} roomId={roomId} />
    </div>
  )
}
