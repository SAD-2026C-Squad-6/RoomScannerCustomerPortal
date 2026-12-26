import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): the home page's backend calls. No React, no state.
// The home page only reads: the city list and one search for the featured stays.

// Three parts of the page need the cities: they share one request. A failed request is not kept.
let cities = null
// One search per city and dates, kept for a few minutes: prices and rooms left change, so an old answer is not reused.
const stays = new Map() // key → { request, at }
export const STAYS_MAX_AGE_MS = 5 * 60_000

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
    const kept = stays.get(key)
    if (!kept || Date.now() - kept.at > STAYS_MAX_AGE_MS) {
      const entry = { at: Date.now() }
      entry.request = httpClient
        .get(API_PATHS.search.search, { params: { cityId, checkIn, checkOut, pageSize: 20 } })
        .then((body) => body.providers ?? [])
        .catch((error) => {
          if (stays.get(key) === entry) stays.delete(key) // a newer search may have taken its place
          throw error
        })
      stays.set(key, entry)
    }
    return stays.get(key).request
  },
}
