import { useCallback, useEffect, useState } from 'react'
import { connectNotificationSocket } from '../../../shared/socket/socketClient'
import { useAuthStore, useSession } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { notificationService } from '../services/notificationService'
import { refreshUnreadCount } from './refreshUnreadCount'

// Hook layer (FE-L03): live notices for a signed-in customer (Internal contract §9a.1). Use it once, in the layout.
// It keeps the connection open, puts each new notice in the store, and gives back the ones to show as a toast.
//   onSync()  called when the membership should be read again: after connecting and on return to this browser tab.
//             Must be the same function on every render: a new one would open a new connection.

const MOST_TOASTS = 3

export function useLiveNotifications({ onSync }) {
  const { isSignedIn, role } = useSession()
  const generation = useAuthStore((state) => state.generation)
  const isCustomer = isSignedIn && role === 'CUSTOMER'
  const [toasts, setToasts] = useState([]) // newest first

  useEffect(() => {
    if (!isCustomer) return undefined
    let isOver = false // signed out, or another account: a late answer is dropped
    const shown = new Set() // each notice gives one toast, also when it is sent twice

    // Gets what was missed while there was no connection. Works in any order with live notices: merge() matches the ids.
    const loadNewest = async () => {
      onSync()
      try {
        const page = await notificationService.getNotifications()
        if (!isOver) useNotificationStore.getState().merge(page.items)
      } catch {
        // Nothing to show: the inbox loads the list again and shows its own error.
      }
    }

    const handleNotification = (notification) => {
      useNotificationStore.getState().addPushed(notification) // the bell goes up at once
      refreshUnreadCount() // and then gets the exact number
      if (shown.has(notification.notificationId)) return
      shown.add(notification.notificationId)
      setToasts((current) => [notification, ...current].slice(0, MOST_TOASTS))
    }

    const close = connectNotificationSocket({
      onReady: () => {
        loadNewest()
        refreshUnreadCount()
      },
      onNotification: handleNotification,
    })

    // The bell asks for its number by itself then (useUnreadCount).
    const loadWhenVisible = () => {
      if (document.visibilityState === 'visible') loadNewest()
    }
    document.addEventListener('visibilitychange', loadWhenVisible)

    // Premium has ended: event notices are hidden. Signing out empties the membership too, but then there is nothing to do.
    const stopWatching = useMembershipStore.subscribe((state, previous) => {
      const hasEnded = previous.isPremium && !state.isPremium
      if (!hasEnded || useAuthStore.getState().generation !== generation) return
      useNotificationStore.getState().removeEvents()
      setToasts((current) => current.filter((notice) => notice.kind !== 'EVENT'))
      refreshUnreadCount()
    })

    return () => {
      isOver = true
      close()
      document.removeEventListener('visibilitychange', loadWhenVisible)
      stopWatching()
      setToasts([])
    }
  }, [isCustomer, generation, onSync])

  const closeToast = useCallback((notificationId) => {
    setToasts((current) => current.filter((notice) => notice.notificationId !== notificationId))
  }, [])

  return { toasts, closeToast }
}
