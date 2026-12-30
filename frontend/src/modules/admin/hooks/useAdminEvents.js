import { useEffect, useState } from 'react'
import { adminEventService } from '../services/adminEventService'

// Hook layer (FE-L03): the admin's list of events (GET /admin/events), 20 a page, with "Load more".
// `replace(event)` puts a saved event in place without reloading the page; `reload()` starts again from the top.
export function useAdminEvents() {
  const [events, setEvents] = useState([])
  const [nextCursor, setNextCursor] = useState(null)
  const [status, setStatus] = useState('loading') // loading | success | error
  const [isLoadingMore, setIsLoadingMore] = useState(false)
  const [errorMessage, setErrorMessage] = useState(null)

  const showFirstPage = (page) => {
    setEvents(page.items)
    setNextCursor(page.nextCursor)
    setErrorMessage(null)
    setStatus('success')
  }
  const showError = (error) => {
    setErrorMessage(error.message)
    setStatus('error')
  }

  // The first page when the page opens (the same way as useAllCities: state is set only once the answer is in).
  useEffect(() => {
    let ignore = false
    adminEventService
      .list()
      .then((page) => !ignore && showFirstPage(page))
      .catch((error) => !ignore && showError(error))
    return () => {
      ignore = true
    }
  }, [])

  const reload = async () => {
    setStatus('loading')
    setErrorMessage(null)
    try {
      showFirstPage(await adminEventService.list())
    } catch (error) {
      showError(error)
    }
  }

  const loadMore = async () => {
    setIsLoadingMore(true)
    setErrorMessage(null)
    try {
      const page = await adminEventService.list({ cursor: nextCursor })
      // An event edited to a later date can come again on the next page: the new copy replaces the one shown.
      setEvents((shown) => [...shown.filter((old) => !page.items.some((event) => event.eventId === old.eventId)), ...page.items])
      setNextCursor(page.nextCursor)
    } catch (error) {
      setErrorMessage(error.message) // the events already shown stay
    } finally {
      setIsLoadingMore(false)
    }
  }

  const replace = (saved) => setEvents((shown) => shown.map((event) => (event.eventId === saved.eventId ? saved : event)))

  return { events, status, errorMessage, hasMore: Boolean(nextCursor), isLoadingMore, loadMore, reload, replace }
}
