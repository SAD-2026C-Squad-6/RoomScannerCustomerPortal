import { useParams } from 'react-router-dom'
import { BookingPanel } from '../modules/booking'
import { RoomDetails } from '../modules/room'

// Room detail (wireframe §03): the Room module's details and the Booking module's panel side by side.
// The modules never import each other, so this page hands the room's price and rooms left to the panel.
export function RoomDetailPage() {
  const { providerId, roomId } = useParams()
  return (
    <RoomDetails
      providerId={providerId}
      roomId={roomId}
      renderBookingPanel={({ room }) => (
        <BookingPanel
          providerId={providerId}
          roomId={roomId}
          pricePerNight={room.pricePerNight}
          maxRooms={room.quantityAvailable}
        />
      )}
    />
  )
}
