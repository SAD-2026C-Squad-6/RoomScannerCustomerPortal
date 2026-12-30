import { useCallback, useEffect, useRef, useState } from 'react'
import { useAuthStore, useSession } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { checkMembership, maySee } from './eventAccess'
import { hasOldEvents, loadPage, noticesToShow, renewIfOld } from './loadPage'
import { refreshUnreadCount } from './refreshUnreadCount'

// Hook layer (FE-L03): the inbox, page by page (`nextCursor` → loadMore() adds the next page).
//   onSync(signal)  reads the membership again and gives back whether that worked. Once the signal is aborted, it must
//                   not save its answer. Called each time the first page is loaded; event notices only show after a check
//                   that worked. Must be the same function on every render.
// view: 'all' | 'unread'   status: 'loading' | 'success' | 'error'
// The notices are in the shared notificationStore, because the bell and My bookings use them too. Only what this page
// needs alone (loading, error, cursor) is kept here.

const INITIAL = { nextCursor: null, status: 'loading', errorMessage: null }

// Puts a new list in the store and leaves the number on the bell as it is. `before` are the notices from when the list
// was asked for: a live notice that came in since then may be missing in the answer, so it is kept. So is an event notice
// that was taken away meanwhile and brought back by a newer answer.
const showNewList = (page, before) => {
  const { items: now, replaceAll, merge, unreadCount } = useNotificationStore.getState()
  const isKept = (notice) => notice.kind === 'EVENT' && hasOldEvents(page)
  const known = new Set(before.filter((notice) => !isKept(notice)).map((notice) => notice.notificationId))
  replaceAll(noticesToShow(page), unreadCount)
  merge(now.filter((notice) => !known.has(notice.notificationId)))
}

export function useNotifications({ view, onSync }) {
  const items = useNotificationStore((store) => store.items)
  const [state, setState] = useState(INITIAL)
  const [isLoadingMore, setIsLoadingMore] = useState(false)
  const [reloadKey, setReloadKey] = useState(0) // bump to load the same list again ("Try again")
  const listId = useRef(0) // changes with every new list: a late answer for an older one is dropped
  const { isSignedIn } = useSession()
  const generation = useAuthStore((store) => store.generation) // changes when another customer signs in

  const getPage = useCallback(
    (cursor) => loadPage({ unreadOnly: view === 'unread' }, { cursor }),
    [view],
  )

  // Is an answer still for the list on screen? The session is read from the store, because it changes a moment before
  // React starts the new list.
  const isCurrent = useCallback(
    (mine) => mine === listId.current && useAuthStore.getState().generation === generation,
    [generation],
  )

  // Another view or another customer starts a new list from the first page. The bell's number is asked again, so the two
  // agree.
  // The list is also loaded once more when the customer may see event notices again, because the live connection only
  // brings the newest notices of All. There are two cases:
  //   1. A membership check works again after a failed one. While the list is still loading, renewIfOld does this.
  //   2. Premium starts again after it had ended. Also while the list is still loading: the backend may have left the
  //      event notices out. Not before the first check after signing in: that one only tells us what the customer has.
  useEffect(() => {
    const mine = ++listId.current
    let isLoaded = false
    let isAskedAgain = false // both cases can come together, but the list is loaded only once
    setState(INITIAL)
    setIsLoadingMore(false)
    if (!isSignedIn) return undefined
    refreshUnreadCount()
    const before = useNotificationStore.getState().items
    const loadAgain = () => {
      if (isAskedAgain) return
      isAskedAgain = true
      setReloadKey((key) => key + 1)
    }
    const stopWatchingChecks = useNotificationStore.subscribe((now, previous) => {
      const worksAgain = previous.isMembershipKnown === false && now.isMembershipKnown
      if (isLoaded && worksAgain && maySee({ kind: 'EVENT' })) loadAgain()
    })
    const stopWatchingPremium = useMembershipStore.subscribe((now, previous) => {
      const hasStarted = !previous.isPremium && now.isPremium
      if (hasStarted && useNotificationStore.getState().isMembershipKnown !== null) loadAgain()
    })
    Promise.all([getPage(null), checkMembership(onSync)])
      .then(async ([firstAnswer]) => {
        if (!isCurrent(mine)) return
        const page = await renewIfOld(firstAnswer, () => getPage(null))
        if (!isCurrent(mine)) return
        showNewList(page, before)
        isLoaded = true
        setState({ ...INITIAL, nextCursor: page.nextCursor ?? null, status: 'success' })
      })
      .catch((error) => isCurrent(mine) && setState({ ...INITIAL, status: 'error', errorMessage: error.message }))
    return () => {
      stopWatchingChecks()
      stopWatchingPremium()
      listId.current += 1 // leaving the page: drop any answer still on its way
    }
  }, [getPage, reloadKey, isCurrent, isSignedIn, onSync])

  const reload = useCallback(() => setReloadKey((key) => key + 1), [])

  const loadMore = async () => {
    const mine = listId.current
    if (!state.nextCursor || isLoadingMore || !isCurrent(mine)) return
    setIsLoadingMore(true)
    setState((current) => ({ ...current, errorMessage: null }))
    try {
      const page = await getPage(state.nextCursor)
      if (!isCurrent(mine)) return
      useNotificationStore.getState().merge(noticesToShow(page))
      setState((current) => ({ ...current, nextCursor: page.nextCursor ?? null }))
    } catch (error) {
      // The notices already on screen stay.
      if (isCurrent(mine)) setState((current) => ({ ...current, errorMessage: error.message }))
    } finally {
      if (isCurrent(mine)) setIsLoadingMore(false)
    }
  }

  return {
    // Under Unread, a notice that was just marked as read leaves the list.
    notifications: view === 'unread' ? items.filter((notice) => notice.readAt == null) : items,
    status: state.status,
    errorMessage: state.errorMessage,
    hasMore: state.nextCursor !== null,
    isLoadingMore,
    loadMore,
    reload,
  }
}
