import { useEffect, useState } from 'react'
import { API_PATHS } from '../config/apiPaths'
import { httpClient } from '../http/httpClient'

// GET /countries once per visit; the list is then kept in memory. Used by CountrySelect (Auth and Profile).
let cached = null

export function useCountries() {
  const [countries, setCountries] = useState(cached ?? [])
  const [hasFailed, setHasFailed] = useState(false)

  useEffect(() => {
    if (cached) return undefined
    let ignore = false
    httpClient
      .get(API_PATHS.reference.countries)
      .then((data) => {
        cached = data.countries
        if (!ignore) setCountries(cached)
      })
      .catch(() => !ignore && setHasFailed(true))
    return () => {
      ignore = true
    }
  }, [])

  return { countries, hasFailed }
}
