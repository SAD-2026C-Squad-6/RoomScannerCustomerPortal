import { useEffect } from 'react'
import { useAuthStore, useSession } from '../../../shared/state/authStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { refreshUnreadCount } from './refreshUnreadCount'

// Hook layer (FE-L03): the number on the bell. Loaded after sign in, and again when the customer comes back to this
// browser tab. The inbox lowers it when a notice is read. Live notices raise it (useLiveNotifications).
export function useUnreadCount() {
  const { isSignedIn, role } = useSession()
  const generation = useAuthStore((state) => state.generation)
  const isCustomer = isSignedIn && role === 'CUSTOMER'

  useEffect(() => {
    if (!isCustomer) return undefined
    const refreshWhenVisible = () => {
      if (document.visibilityState === 'visible') refreshUnreadCount()
    }
    refreshUnreadCount()
    document.addEventListener('visibilitychange', refreshWhenVisible)
    return () => document.removeEventListener('visibilitychange', refreshWhenVisible)
  }, [isCustomer, generation]) // `generation`: another customer signed in

  return { isCustomer, unreadCount: useNotificationStore((state) => state.unreadCount) }
}
