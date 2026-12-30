import { useEffect } from 'react'
import { useAuthStore, useSession } from '../../../shared/state/authStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { onReturn } from './onReturn'
import { refreshUnreadCount } from './refreshUnreadCount'

// Hook layer (FE-L03): the number on the bell. Loaded after sign in, and again when the customer comes back to the
// page. The inbox lowers it when a notice is read. Live notices raise it (useLiveNotifications).
export function useUnreadCount() {
  const { isSignedIn, role } = useSession()
  const generation = useAuthStore((state) => state.generation)
  const isCustomer = isSignedIn && role === 'CUSTOMER'

  useEffect(() => {
    if (!isCustomer) return undefined
    refreshUnreadCount()
    return onReturn(refreshUnreadCount)
  }, [isCustomer, generation]) // `generation`: another customer signed in

  return { isCustomer, unreadCount: useNotificationStore((state) => state.unreadCount) }
}
