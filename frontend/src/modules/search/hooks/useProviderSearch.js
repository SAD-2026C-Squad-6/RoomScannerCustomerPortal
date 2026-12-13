import { useCallback, useEffect, useState } from 'react'
import { searchService } from '../services/searchService'

// Hook layer (FE-L03): runs GET /search for the submitted criteria and keeps the result list.
// Paging follows the contract (CP-SEARCH-M02): `nextCursor` → loadMore() appends the next page.

const INITIAL = { providers: [], nextCursor: null, status: 'loading', errorMessage: null }

export function useProviderSearch(criteria) {
  const [state, setState] = useState(INITIAL)
  const [isLoadingMore, setIsLoadingMore] = useState(false)
  const [reloadKey, setReloadKey] = useState(0) // bump to run the same search again ("Try again")

  // A new search replaces the list. `ignore` drops an answer that arrives after a newer search started.
  useEffect(() => {
    let ignore = false
    setState((current) => ({ ...current, status: 'loading', errorMessage: null }))
    searchService
      .searchProviders(criteria)
      .then((page) => {
        if (ignore) return
        setState({ providers: page.providers, nextCursor: page.nextCursor ?? null, status: 'success', errorMessage: null })
      })
      .catch((error) => {
        if (ignore) return
        setState({ providers: [], nextCursor: null, status: 'error', errorMessage: error.message })
      })
    return () => {
      ignore = true
    }
  }, [criteria, reloadKey])

  const reload = useCallback(() => setReloadKey((key) => key + 1), [])

  const loadMore = useCallback(async () => {
    if (!state.nextCursor || isLoadingMore) return
    setIsLoadingMore(true)
    try {
      const page = await searchService.searchProviders(criteria, { cursor: state.nextCursor })
      setState((current) => ({
        ...current,
        providers: [...current.providers, ...page.providers],
        nextCursor: page.nextCursor ?? null,
      }))
    } catch (error) {
      setState((current) => ({ ...current, errorMessage: error.message }))
    } finally {
      setIsLoadingMore(false)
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
