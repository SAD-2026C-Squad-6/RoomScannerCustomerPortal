import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): the Search module's backend calls. No React, no state.

export const PAGE_SIZE = 20 // fixed with Team 11

// Turns the UI's criteria into the query string of GET /search (External contract §4).
// City, dates and page size are always sent; the other fields only when filled.
// Lists are comma separated (…&amenities=FREE_WIFI,KITCHEN).
// If the contract changes, this is the one place to touch.
export function toSearchParams(
  { cityId, keyword, providerTypes = [], roomTypes = [], amenities = [], checkIn, checkOut },
  cursor = null,
) {
  const params = { cityId, checkIn, checkOut, pageSize: PAGE_SIZE }
  if (keyword?.trim()) params.keyword = keyword.trim()
  if (providerTypes.length > 0) params.providerTypes = providerTypes.join(',')
  if (roomTypes.length > 0) params.roomTypes = roomTypes.join(',')
  if (amenities.length > 0) params.amenities = amenities.join(',')
  if (cursor) params.cursor = cursor
  return params
}

// The other way round: reads a search back from the page's link. A field that is not in the link is null, '' or [].
export function fromSearchParams(query) {
  const params = new URLSearchParams(query)
  const list = (field) => params.get(field)?.split(',') ?? []
  return {
    cityId: params.get('cityId'),
    keyword: params.get('keyword') ?? '',
    checkIn: params.get('checkIn'),
    checkOut: params.get('checkOut'),
    providerTypes: list('providerTypes'),
    roomTypes: list('roomTypes'),
    amenities: list('amenities'),
  }
}

export const searchService = {
  // GET /cities → { cities: [{ cityId, name, countryCode, timeZone }] }
  getCities: () => httpClient.get(API_PATHS.search.cities).then((body) => body.cities),

  // GET /search → { providers: [...], nextCursor }
  searchProviders: (criteria, { cursor = null } = {}) =>
    httpClient.get(API_PATHS.search.search, { params: toSearchParams(criteria, cursor) }),
}
