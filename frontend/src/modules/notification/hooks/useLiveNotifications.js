import { useCallback, useEffect, useState } from 'react'
import { connectNotificationSocket } from '../../../shared/socket/socketClient'
import { useAuthStore, useSession } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { loadPage } from './loadPage'
import { refreshUnreadCount } from './refreshUnreadCount'

// Hook layer (FE-L03): live notices for a signed-in customer (Internal contract §9a.1). Use it once, in the layout.
// It keeps the connection open, puts each new notice in the store, and gives back the ones to show as a toast.
//   onSync()  reads the membership again and gives back whether that worked. Called after connecting, on return to
//             this browser tab, and every 60 seconds while Premium is active. Must be the same function on every
//             render: a new one would open a new connection.

const MOST_TOASTS = 3
const MOST_HELD = 100 // the server's queue is as long; anything older is in the inbox
const CHECK_EVERY = 60_000 // the membership, in ms

export function useLiveNotifications({ onSync }) {
  const { isSignedIn, role } = useSession()
  const generation = useAuthStore((state) => state.generation)
  const isCustomer = isSignedIn && role === 'CUSTOMER'
  const [toasts, setToasts] = useState([]) // newest first

  useEffect(() => {
    if (!isCustomer) return undefined
    let isOver = false
    // Signed out, or another account: anything late is dropped. The session changes a moment before React cleans up.
    const isCurrent = () => !isOver && useAuthStore.getState().generation === generation
    const shown = new Set() // each notice gives one toast, also when it is sent twice
    let held = null // live notices that wait for the inbox, oldest first; null when nothing is loading
    let latestLoad = 0
    let isMembershipKnown = false // did the last check work?

    // Event notices are only for Premium. Asked at the moment a notice goes into the store, because Premium can end while
    // the notice is on its way.
    const maySee = ({ kind }) => kind !== 'EVENT' || (isMembershipKnown && useMembershipStore.getState().isPremium)

    const hideEvents = () => {
      useNotificationStore.getState().removeEvents()
      setToasts((current) => current.filter((notice) => notice.kind !== 'EVENT'))
      refreshUnreadCount()
    }

    const show = (notification) => {
      if (!maySee(notification)) return
      useNotificationStore.getState().addPushed(notification) // the bell goes up at once
      if (shown.has(notification.notificationId)) return
      shown.add(notification.notificationId)
      setToasts((current) => [notification, ...current].slice(0, MOST_TOASTS))
    }

    const handleNotification = (notification) => {
      if (!isCurrent()) return
      if (held) {
        held = [...held, notification].slice(-MOST_HELD)
        return
      }
      show(notification)
      refreshUnreadCount() // the exact number
    }

    // Gets what was missed while there was no connection. Live notices wait until it is in, so an older inbox answer
    // never comes on top of a newer notice. When it is asked again meanwhile, only the newest answer counts.
    // If the inbox can't be loaded, they are shown without it: the inbox page loads the list again and shows its own error.
    const loadNewest = async () => {
      const mine = ++latestLoad
      held ??= []
      const [page, isChecked] = await Promise.all([loadPage().catch(() => null), onSync()])
      if (!isCurrent() || mine !== latestLoad) return
      isMembershipKnown = isChecked
      if (!isChecked) hideEvents()
      if (page) useNotificationStore.getState().merge(page.items.filter(maySee))
      const waiting = held
      held = null
      waiting.forEach(show)
      if (waiting.length > 0) refreshUnreadCount()
    }

    // Premium can end while the page stays open. Only the membership is read, not the inbox. When it says that Premium has
    // ended, stopWatching below takes the event notices away.
    const checkMembership = async () => {
      const { isPremium } = useMembershipStore.getState()
      if (document.visibilityState !== 'visible' || !isPremium || held) return // held: loadNewest is checking already
      const load = latestLoad
      const isChecked = await onSync()
      if (!isCurrent() || load !== latestLoad) return // loadNewest has started meanwhile, with a newer check
      const wasKnown = isMembershipKnown
      isMembershipKnown = isChecked
      if (wasKnown && !isChecked) hideEvents()
      if (!wasKnown && isChecked) loadNewest() // it works again: the event notices come back
    }
    const timer = setInterval(checkMembership, CHECK_EVERY)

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

    // Premium has ended. Signing out empties the membership too, but then there is nothing to do.
    const stopWatching = useMembershipStore.subscribe((state, previous) => {
      const hasEnded = previous.isPremium && !state.isPremium
      if (hasEnded && isCurrent()) hideEvents()
    })

    return () => {
      isOver = true
      close()
      clearInterval(timer)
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
