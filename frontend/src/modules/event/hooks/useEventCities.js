import { useEffect, useState } from 'react'
import { eventService } from '../services/eventService'

// Hook layer (FE-L03): the cities, for the filter and for the city name of an event (an event only has a cityId).
// If they can't be loaded the list stays empty: the events still show, only without a city name.
export function useEventCities() {
  const [cities, setCities] = useState([])

  useEffect(() => {
    let ignore = false
    eventService
      .getCities()
      .then((list) => !ignore && setCities(list))
      .catch(() => {})
    return () => {
      ignore = true
    }
  }, [])

  const cityNameOf = (cityId) => cities.find((city) => city.cityId === cityId)?.name ?? null

  return { cities, cityNameOf }
}
