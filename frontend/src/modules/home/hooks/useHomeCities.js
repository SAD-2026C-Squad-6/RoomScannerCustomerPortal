import { useEffect, useState } from 'react'
import { homeService } from '../services/homeService'
import { COUNTRY_NAMES } from '../utils/homeLinks'

// Hook layer (FE-L03): the cities for the hero search and the city ribbon (Vietnam and Australia only).
export function useHomeCities() {
  const [cities, setCities] = useState([])
  const [status, setStatus] = useState('loading') // 'loading' | 'success' | 'error'

  useEffect(() => {
    let ignore = false
    homeService
      .getCities()
      .then((list) => {
        if (ignore) return
        setCities(list.filter((city) => COUNTRY_NAMES[city.countryCode]))
        setStatus('success')
      })
      .catch(() => !ignore && setStatus('error'))
    return () => {
      ignore = true
    }
  }, [])

  return { cities, status }
}
