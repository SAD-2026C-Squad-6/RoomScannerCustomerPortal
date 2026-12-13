import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): the Search module's backend calls. No React, no state.

// Turns the UI's criteria into the query string of GET /search (API contract, §4).
// Only the filled fields are sent; lists are comma separated (…&services=FREE_WIFI,KITCHEN).
// If the contract changes (e.g. roomType becomes a list), this is the one place to touch.
export function toSearchParams({ cityId, term, roomTypes = [], services = [] }, cursor = null) {
  const params = { cityId }
  if (term?.trim()) params.term = term.trim()
  if (roomTypes.length > 0) params.roomType = roomTypes.join(',')
  if (services.length > 0) params.services = services.join(',')
  if (cursor) params.cursor = cursor
  return params
}

export const searchService = {
  // GET /cities → { cities: [{ cityId, name, countryCode, timeZone }] }
  getCities: () => httpClient.get(API_PATHS.search.cities).then((body) => body.cities),

  // GET /search → { providers: [...], nextCursor }
  searchProviders: (criteria, { cursor = null } = {}) =>
    httpClient.get(API_PATHS.search.search, { params: toSearchParams(criteria, cursor) }),
}
