import { useReloadMembership } from '../modules/membership'
import { NotificationList } from '../modules/notification'

// The modules never import each other: this page gives the inbox the membership check.
export function NotificationsPage() {
  const reloadMembership = useReloadMembership()
  return <NotificationList onSync={reloadMembership} />
}
