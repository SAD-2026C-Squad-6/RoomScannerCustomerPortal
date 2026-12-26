import { useParams } from 'react-router-dom'
import { EventDetails } from '../modules/event'

export function EventDetailPage() {
  const { eventId } = useParams()
  return <EventDetails eventId={eventId} />
}
