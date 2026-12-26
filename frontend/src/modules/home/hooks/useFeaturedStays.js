import { useEffect, useState } from 'react'
import { defaultStayDates } from '../../../shared/format/formatDate'
import { homeService } from '../services/homeService'
import { FEATURED_CITY_ID, topRated } from '../utils/homeLinks'

// Hook layer (FE-L03): the best rated stays in the featured city, for the default dates.
export function useFeaturedStays() {
  const [stay] = useState(() => ({ cityId: FEATURED_CITY_ID, ...defaultStayDates() }))
  const [providers, setProviders] = useState([])
  const [status, setStatus] = useState('loading') // 'loading' | 'success' | 'error'

  useEffect(() => {
    let ignore = false
    homeService
      .searchStays(stay)
      .then((list) => {
        if (ignore) return
        setProviders(topRated(list))
        setStatus('success')
      })
      .catch(() => !ignore && setStatus('error'))
    return () => {
      ignore = true
    }
  }, [stay])

  return { providers, status, stay }
}
