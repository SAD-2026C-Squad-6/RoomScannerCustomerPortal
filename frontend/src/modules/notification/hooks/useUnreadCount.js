import { useEffect } from 'react'
import { useAuthStore, useSession } from '../../../shared/state/authStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { notificationService } from '../services/notificationService'

// Hook layer (FE-L03): the number on the bell, loaded once after sign in. Live updates come with the inbox page (#46).
export function useUnreadCount() {
  const { isSignedIn, role } = useSession()
  const generation = useAuthStore((state) => state.generation)
  const isCustomer = isSignedIn && role === 'CUSTOMER'

  useEffect(() => {
    if (!isCustomer) return
    notificationService
      .countUnread()
      .then((count) => {
        if (useAuthStore.getState().generation === generation) useNotificationStore.getState().setUnreadCount(count)
      })
      .catch(() => {}) // the bell then has no number; the inbox shows its own error
  }, [isCustomer, generation])

  return { isCustomer, unreadCount: useNotificationStore((state) => state.unreadCount) }
}
