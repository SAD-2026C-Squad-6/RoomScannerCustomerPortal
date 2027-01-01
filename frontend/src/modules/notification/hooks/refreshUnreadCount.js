import { useAuthStore } from '../../../shared/state/authStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { notificationService } from '../services/notificationService'

let latestRequest = 0

// Asks the backend for the unread number and gives it to the store. Used by the bell and by the inbox.
// If it fails, the bell keeps the number it had. An answer for a customer who has signed out meanwhile is dropped, and
// so is a slow answer when the number was asked again after it, or when the event notices were taken away meanwhile: the
// old number counted them too.
// After a failed membership check it doesn't ask: the backend's number counts the event notices that are hidden now.
// checkMembership asks again when a check works.
export async function refreshUnreadCount() {
  const mine = ++latestRequest
  const { generation } = useAuthStore.getState()
  const { eventsRemoved, isMembershipKnown } = useNotificationStore.getState()
  if (isMembershipKnown === false) return
  try {
    const count = await notificationService.countUnread()
    if (mine !== latestRequest || useAuthStore.getState().generation !== generation) return
    if (useNotificationStore.getState().eventsRemoved !== eventsRemoved) return
    useNotificationStore.getState().setUnreadCount(count)
  } catch {
    // Nothing to show: the bell is only a hint, and the inbox shows its own error.
  }
}
