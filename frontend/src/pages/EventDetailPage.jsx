import { useParams } from 'react-router-dom'
import { EventDetails } from '../modules/event'
import { useReloadMembership } from '../modules/membership'

// Connects the two modules like EventsPage.
export function EventDetailPage() {
  const { eventId } = useParams()
  const reloadMembership = useReloadMembership()
  return <EventDetails eventId={eventId} onPremiumRequired={reloadMembership} />
}
