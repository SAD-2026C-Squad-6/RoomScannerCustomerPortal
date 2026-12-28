import { useAuthStore } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { refreshUnreadCount } from './refreshUnreadCount'

// Event notices are only for Premium (Internal contract §9a.1). Used by the live connection and by the inbox.

// May this notice be shown? Ask at the moment it goes into the store, because Premium can end while it is on its way.
export function maySee({ kind }) {
  return kind !== 'EVENT' || (useNotificationStore.getState().isMembershipKnown && useMembershipStore.getState().isPremium)
}

// Premium has ended: takes the event notices away. The bell counted them too, so its number is asked again.
export function hideEvents() {
  useNotificationStore.getState().removeEvents()
  refreshUnreadCount()
}

let latestCheck = 0

// Runs the membership check (onSync) and remembers whether it worked. If not, the event notices and the old number on
// the bell go away. The number is not asked again: if the sign-in service was busy, that would ask it for a new token again.
// Only the newest check counts, and only for the customer it was started for.
export async function checkMembership(onSync) {
  const mine = ++latestCheck
  const { generation } = useAuthStore.getState()
  const hasWorked = await onSync()
  if (mine !== latestCheck || useAuthStore.getState().generation !== generation) return
  useNotificationStore.getState().setMembershipKnown(hasWorked)
  if (!hasWorked) useNotificationStore.getState().removeEvents()
}
