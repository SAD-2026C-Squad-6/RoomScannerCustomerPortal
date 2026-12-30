import { useCallback, useEffect, useState } from 'react'
import { connectNotificationSocket } from '../../../shared/socket/socketClient'
import { useAuthStore, useSession } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { checkMembership, hideEvents, isCheckingMembership, maySee } from './eventAccess'
import { loadPage, noticesToShow, renewIfOld } from './loadPage'
import { refreshUnreadCount } from './refreshUnreadCount'

// Hook layer (FE-L03): live notices for a signed-in customer (Internal contract §9a.1). Use it once, in the layout.
// It keeps the connection open, puts each new notice in the store, and gives back the ones to show as a toast.
//   onSync(signal)  reads the membership again and gives back whether that worked. Once the signal is aborted, it must
//                   not save its answer. Called after connecting, on return to this browser tab, and every 60 seconds
//                   while Premium is active. Must be the same function on every render: a new one would open a new
//                   connection.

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

    // The store has removed its event notices: the ones in a toast, and the ones that wait for the inbox, go too.
    const stopWatchingEvents = useNotificationStore.subscribe((state, previous) => {
      if (state.eventsRemoved === previous.eventsRemoved) return
      const isNoEvent = ({ kind }) => kind !== 'EVENT'
      if (held) held = held.filter(isNoEvent)
      setToasts((current) => current.filter(isNoEvent))
    })

    const show = (notification) => {
      if (!maySee(notification)) return
      const { addPushed, merge } = useNotificationStore.getState()
      // Sent a second time: it is in the list, but the bell doesn't count it again.
      if (shown.has(notification.notificationId)) {
        merge([notification])
        return
      }
      addPushed(notification) // the bell goes up at once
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
      const [page] = await Promise.all([loadPage().catch(() => null), checkMembership(onSync)])
      if (!isCurrent() || mine !== latestLoad) return
      if (page) useNotificationStore.getState().merge(noticesToShow(page))
      const waiting = held
      held = null
      waiting.forEach(show)
      if (waiting.length > 0) refreshUnreadCount()
      // Only the event notices can still be missing: the live notices above don't wait for them.
      const newest = page && (await renewIfOld(page, loadPage).catch(() => page))
      if (newest === page || !isCurrent() || mine !== latestLoad) return
      useNotificationStore.getState().merge(noticesToShow(newest))
    }

    // Premium can end while the page stays open. Only the membership is read, not the inbox, and a slow inbox doesn't
    // hold it back. When it says that Premium has ended, stopWatchingPremium below takes the event notices away. After a
    // failed check the timer pauses, so it never asks a busy service again and again: the next check comes after
    // connecting, on return to the tab, or from the inbox.
    const checkPremium = () => {
      const { isMembershipKnown } = useNotificationStore.getState()
      if (!isMembershipKnown || !useMembershipStore.getState().isPremium) return
      if (document.visibilityState === 'visible' && !isCheckingMembership()) checkMembership(onSync)
    }
    const timer = setInterval(checkPremium, CHECK_EVERY)

    const close = connectNotificationSocket({
      onReady: () => {
        loadNewest()
        refreshUnreadCount()
      },
      onNotification: handleNotification,
      // Without a token the membership can't be checked, so this counts as a failed check. It also pauses the timer.
      onPause: () => {
        if (isCurrent()) checkMembership(async () => false)
      },
    })

    // The bell asks for its number by itself then (useUnreadCount).
    const loadWhenVisible = () => {
      if (document.visibilityState === 'visible') loadNewest()
    }
    document.addEventListener('visibilitychange', loadWhenVisible)

    // Premium has ended. Signing out empties the membership too, but then there is nothing to do.
    const stopWatchingPremium = useMembershipStore.subscribe((state, previous) => {
      const hasEnded = previous.isPremium && !state.isPremium
      if (hasEnded && isCurrent()) hideEvents()
    })

    return () => {
      isOver = true
      close()
      clearInterval(timer)
      document.removeEventListener('visibilitychange', loadWhenVisible)
      stopWatchingPremium()
      stopWatchingEvents()
      setToasts([])
    }
  }, [isCustomer, generation, onSync])

  const closeToast = useCallback((notificationId) => {
    setToasts((current) => current.filter((notice) => notice.notificationId !== notificationId))
  }, [])

  return { toasts, closeToast }
}
