import { useEffect, useState } from 'react'
import { searchService } from '../services/searchService'
import { toSupportedCities } from '../utils/cityLabels'

// Hook layer (FE-L03): loads the city list for the dropdown (Vietnam and Australia only).
export function useCities() {
  const [cities, setCities] = useState([])
  const [status, setStatus] = useState('loading') // 'loading' | 'success' | 'error'

  useEffect(() => {
    let ignore = false
    searchService
      .getCities()
      .then((list) => {
        if (ignore) return
        setCities(toSupportedCities(list))
        setStatus('success')
      })
      .catch(() => !ignore && setStatus('error'))
    return () => {
      ignore = true
    }
  }, [])

  return { cities, status }
}
