import { useMemo } from 'react'
import { useAllCities } from '../../../shared/hooks/useAllCities'
import { toSupportedCities } from '../utils/cityLabels'

// Hook layer (FE-L03): the cities for the dropdown (Vietnam and Australia only, sorted). The shared hook loads them.
export function useCities() {
  const { cities, status } = useAllCities()
  return { cities: useMemo(() => toSupportedCities(cities), [cities]), status }
}
