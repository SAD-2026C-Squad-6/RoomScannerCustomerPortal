import { useRoomDetails } from '../hooks/useRoomDetails'

// Placeholder component. The room's details, gallery and amenities are built in card #45.
// The page passes the ids from the URL; the component loads its own data through its hook.
export function RoomDetails({ providerId, roomId }) {
  const { room } = useRoomDetails(providerId, roomId)
  return (
    <section aria-label="Room details">
      <h1>Room details</h1>
      <p>{room ? `Room ${room.roomId}: coming in card #45.` : 'Coming in card #45.'}</p>
    </section>
  )
}
