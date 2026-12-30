import { useCallback, useEffect, useRef, useState } from 'react'
import { eventService } from '../services/eventService'

// Hook layer (FE-L03): the event list, page by page (`nextCursor` → loadMore() adds the next page).
// view: 'all' | 'favorites'. The city and date filters only work for 'all'.
// status: 'loading' | 'success' | 'error' | 'premiumRequired' (the backend checks Premium on every call)

const INITIAL = { events: [], nextCursor: null, status: 'loading', errorMessage: null }

const failed = (error) =>
  error.code === 'PREMIUM_REQUIRED'
    ? { ...INITIAL, status: 'premiumRequired' }
    : { ...INITIAL, status: 'error', errorMessage: error.message }

export function useEvents({ view, cityId, fromDate }) {
  const [state, setState] = useState(INITIAL)
  const [isLoadingMore, setIsLoadingMore] = useState(false)
  const [reloadKey, setReloadKey] = useState(0) // bump to load the same list again ("Try again")
  const listId = useRef(0) // changes with every new list: a late answer for an older one is dropped

  const getPage = useCallback(
    (cursor) =>
      view === 'favorites'
        ? eventService.getFavorites({ cursor })
        : eventService.getEvents({ cityId, fromDate }, { cursor }),
    [view, cityId, fromDate],
  )

  // Another view or filter starts a new list from the first page.
  useEffect(() => {
    const mine = ++listId.current
    setState(INITIAL)
    setIsLoadingMore(false)
    getPage(null)
      .then((page) => {
        if (mine !== listId.current) return
        setState({ ...INITIAL, events: page.items, nextCursor: page.nextCursor ?? null, status: 'success' })
      })
      .catch((error) => mine === listId.current && setState(failed(error)))
    return () => {
      listId.current += 1 // leaving the page: drop any answer still on its way
    }
  }, [getPage, reloadKey])

  const reload = useCallback(() => setReloadKey((key) => key + 1), [])

  const loadMore = async () => {
    if (!state.nextCursor || isLoadingMore) return
    const mine = listId.current
    setIsLoadingMore(true)
    setState((current) => ({ ...current, errorMessage: null }))
    try {
      const page = await getPage(state.nextCursor)
      if (mine !== listId.current) return
      setState((current) => ({
        ...current,
        events: [...current.events, ...page.items],
        nextCursor: page.nextCursor ?? null,
      }))
    } catch (error) {
      if (mine !== listId.current) return
      // The events already on screen stay, unless Premium has ended.
      if (error.code === 'PREMIUM_REQUIRED') setState(failed(error))
      else setState((current) => ({ ...current, errorMessage: error.message }))
    } finally {
      if (mine === listId.current) setIsLoadingMore(false)
    }
  }

  // Only changes the list on the screen; useFavorite has already saved it. Under Favourites a removed event leaves.
  const updateFavoriteInList = (eventId, isFavorite) =>
    setState((current) => ({
      ...current,
      events:
        view === 'favorites' && !isFavorite
          ? current.events.filter((event) => event.eventId !== eventId)
          : current.events.map((event) => (event.eventId === eventId ? { ...event, isFavorite } : event)),
    }))

  return {
    events: state.events,
    status: state.status,
    errorMessage: state.errorMessage,
    hasMore: state.nextCursor !== null,
    isLoadingMore,
    loadMore,
    reload,
    updateFavoriteInList,
  }
}
