import { useEffect, useState } from 'react'
import { API_PATHS } from '../config/apiPaths'
import { httpClient } from '../http/httpClient'

// GET /cities → { cities: [{ cityId, name, countryCode, timeZone }] }, loaded when a page opens.
// Used by Events, Notifications and Search. An event or a notice only has a cityId; its name and time zone are here.
// If the cities can't be loaded, the list stays empty: the page still shows, only without the city.
export function useAllCities() {
  const [cities, setCities] = useState([])
  const [status, setStatus] = useState('loading') // 'loading' | 'success' | 'error'

  useEffect(() => {
    let ignore = false
    httpClient
      .get(API_PATHS.search.cities)
      .then((body) => {
        if (ignore) return
        setCities(body.cities)
        setStatus('success')
      })
      .catch(() => !ignore && setStatus('error'))
    return () => {
      ignore = true
    }
  }, [])

  const cityOf = (cityId) => cities.find((city) => city.cityId === cityId) ?? null

  return { cities, status, cityOf }
}
