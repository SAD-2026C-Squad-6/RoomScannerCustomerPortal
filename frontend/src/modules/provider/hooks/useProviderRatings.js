import { useEffect, useState } from 'react'
import { providerService } from '../services/providerService'

// Hook layer (FE-L03): loads the provider's rating statistics. The same answer also brings the newest reviews.

const INITIAL = { ratings: null, status: 'loading', errorMessage: null }

export function useProviderRatings(providerId) {
  const [state, setState] = useState(INITIAL)
  const [reloadKey, setReloadKey] = useState(0) // bump to ask again ("Try again")

  // `ignore` drops the answer when the customer has already left the page.
  useEffect(() => {
    let ignore = false
    providerService
      .getRatings(providerId)
      .then((ratings) => !ignore && setState({ ratings, status: 'success', errorMessage: null }))
      .catch((error) => !ignore && setState({ ratings: null, status: 'error', errorMessage: error.message }))
    return () => {
      ignore = true
    }
  }, [providerId, reloadKey])

  const reload = () => {
    setState(INITIAL)
    setReloadKey((key) => key + 1)
  }

  return { ...state, reload }
}
