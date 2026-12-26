import { useAuthStore } from '../../../shared/state/authStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { notificationService } from '../services/notificationService'

// Asks the backend for the unread number and gives it to the store. Used by the bell and by the inbox.
// If it fails, the bell keeps the number it had. An answer for a customer who has signed out meanwhile is dropped.
export async function refreshUnreadCount() {
  const { generation } = useAuthStore.getState()
  try {
    const count = await notificationService.countUnread()
    if (useAuthStore.getState().generation === generation) useNotificationStore.getState().setUnreadCount(count)
  } catch {
    // Nothing to show: the bell is only a hint, and the inbox shows its own error.
  }
}
