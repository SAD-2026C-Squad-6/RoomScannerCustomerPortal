import { EventList } from '../modules/event'
import { useReloadMembership } from '../modules/membership'

// The modules never import each other: this page tells Membership when Events hears that Premium is required.
export function EventsPage() {
  const reloadMembership = useReloadMembership()
  return <EventList onPremiumRequired={reloadMembership} />
}
