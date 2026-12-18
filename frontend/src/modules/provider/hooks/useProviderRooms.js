import { useEffect, useState } from 'react'
import { providerService } from '../services/providerService'

// Hook layer (FE-L03): loads the provider's rooms for the search in the page's link (`searchQuery`).
// It loads again when that search changes ("Show all rooms") or on "Try again". Without a search it loads nothing.

// The customer is waiting on screen, so the backend gives up on the Provider Portal after 5 s.
const MESSAGES = { PARTNER_TIMEOUT: 'Provider Portal is not responding. Please try again.' }

export function useProviderRooms(providerId, searchQuery) {
  const [state, setState] = useState({ rooms: [], status: 'loading', errorMessage: null })
  const [reloadKey, setReloadKey] = useState(0) // bump to ask again ("Try again")

  // `ignore` drops an answer that arrives after a newer request, or after the customer left the page.
  useEffect(() => {
    if (!searchQuery) return undefined
    let ignore = false
    setState((current) => ({ ...current, status: 'loading', errorMessage: null }))
    providerService
      .getRooms(providerId, searchQuery)
      .then((rooms) => !ignore && setState({ rooms, status: 'success', errorMessage: null }))
      .catch((error) => !ignore && setState({ rooms: [], status: 'error', errorMessage: MESSAGES[error.code] ?? error.message }))
    return () => {
      ignore = true
    }
  }, [providerId, searchQuery, reloadKey])

  const reload = () => setReloadKey((key) => key + 1)

  return { ...state, reload }
}
