import { useCallback, useEffect, useRef, useState } from 'react'
import { searchService } from '../services/searchService'

// Hook layer (FE-L03): runs GET /search for the submitted criteria and keeps the result list.
// Paging follows the contract (CP-SEARCH-M02): `nextCursor` → loadMore() appends the next page.

// The customer is waiting on screen, so the backend gives up on the Provider Portal after 5 s.
const MESSAGES = { PARTNER_TIMEOUT: 'Provider Portal is not responding. Please try again.' }
const messageFor = (error) => MESSAGES[error.code] ?? error.message

const INITIAL = { providers: [], nextCursor: null, status: 'loading', errorMessage: null }

export function useProviderSearch(criteria) {
  const [state, setState] = useState(INITIAL)
  const [isLoadingMore, setIsLoadingMore] = useState(false)
  const [reloadKey, setReloadKey] = useState(0) // bump to run the same search again ("Try again")
  const searchId = useRef(0) // changes with every new search: a "load more" page of an older one is dropped

  // A new search replaces the list. `ignore` drops an answer that arrives after a newer search started.
  useEffect(() => {
    let ignore = false
    searchId.current += 1
    setIsLoadingMore(false)
    setState((current) => ({ ...current, status: 'loading', errorMessage: null }))
    searchService
      .searchProviders(criteria)
      .then((page) => {
        if (ignore) return
        setState({ providers: page.providers, nextCursor: page.nextCursor ?? null, status: 'success', errorMessage: null })
      })
      .catch((error) => {
        if (ignore) return
        setState({ providers: [], nextCursor: null, status: 'error', errorMessage: messageFor(error) })
      })
    return () => {
      ignore = true
    }
  }, [criteria, reloadKey])

  const reload = useCallback(() => setReloadKey((key) => key + 1), [])

  const loadMore = useCallback(async () => {
    if (!state.nextCursor || isLoadingMore) return
    const mine = searchId.current
    setIsLoadingMore(true)
    setState((current) => ({ ...current, errorMessage: null }))
    try {
      const page = await searchService.searchProviders(criteria, { cursor: state.nextCursor })
      if (mine !== searchId.current) return
      setState((current) => ({
        ...current,
        providers: [...current.providers, ...page.providers],
        nextCursor: page.nextCursor ?? null,
      }))
    } catch (error) {
      if (mine === searchId.current) setState((current) => ({ ...current, errorMessage: messageFor(error) }))
    } finally {
      if (mine === searchId.current) setIsLoadingMore(false)
    }
  }, [criteria, state.nextCursor, isLoadingMore])

  return {
    providers: state.providers,
    status: state.status,
    errorMessage: state.errorMessage,
    hasMore: state.nextCursor !== null,
    isLoadingMore,
    loadMore,
    reload,
  }
}
