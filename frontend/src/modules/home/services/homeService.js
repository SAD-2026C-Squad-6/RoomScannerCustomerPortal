import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): the home page's backend calls. No React, no state.
// The home page only reads: the city list and one search for the featured stays.

// Three parts of the page need the cities: they share one request. A failed request is not kept.
let cities = null
const stays = new Map() // one search per city and dates

export const homeService = {
  // GET /cities → [{ cityId, name, countryCode, timeZone }]
  getCities: () => {
    cities ??= httpClient
      .get(API_PATHS.search.cities)
      .then((body) => body.cities)
      .catch((error) => {
        cities = null
        throw error
      })
    return cities
  },

  // GET /search for one city and stay → [provider]. The hero and the featured section share one request.
  searchStays: ({ cityId, checkIn, checkOut }) => {
    const key = [cityId, checkIn, checkOut].join('|')
    if (!stays.has(key)) {
      const request = httpClient
        .get(API_PATHS.search.search, { params: { cityId, checkIn, checkOut, pageSize: 20 } })
        .then((body) => body.providers ?? [])
        .catch((error) => {
          stays.delete(key)
          throw error
        })
      stays.set(key, request)
    }
    return stays.get(key)
  },
}
