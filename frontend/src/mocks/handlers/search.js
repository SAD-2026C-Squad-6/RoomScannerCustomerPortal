import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { MOCK_CITIES, MOCK_PROVIDERS } from '../data/searchData'
import { matchesCityAndType, matchingRooms, searchError } from './searchRules'

// Mocks for search (card #45), from the External contract §4: GET /cities and GET /search.
// The real search runs in the Provider Portal; searchRules.js imitates it, so the page can be tested.
//
// Things to try on the search page:
//   Ho Chi Minh City, no filters → 24 providers in two pages: 20 and 4
//   Brisbane → no providers (empty state)
//   keyword "timeout" → 504 PARTNER_TIMEOUT (the Provider Portal did not answer in 5 s)
//   keyword "he" → hotels with "he" in the name; "Single Bed Free WiFi Homestay" → only homestays

const url = (path) => `${API_BASE_URL}${path}`

// The contract's fields only, with the rooms that match the search.
const toResponse = ({ cityId: _cityId, rating: _rating, ...provider }, rooms) => ({
  ...provider,
  roomSummaries: rooms.map(({ amenities: _amenities, ...room }) => room),
})

export const searchHandlers = [
  http.get(url(API_PATHS.search.cities), () => HttpResponse.json({ cities: MOCK_CITIES })),

  http.get(url(API_PATHS.search.search), ({ request }) => {
    const params = new URL(request.url).searchParams
    const problem = searchError(params)
    if (problem) return problem

    const found = MOCK_PROVIDERS.filter((provider) => matchesCityAndType(provider, params))
      .map((provider) => toResponse(provider, matchingRooms(provider, params)))
      .filter((provider) => provider.roomSummaries.length > 0)

    // The real cursor is opaque; here it is simply the index of the next provider.
    const start = Number(params.get('cursor') ?? 0)
    const end = start + Number(params.get('pageSize') ?? 20)
    return HttpResponse.json({
      providers: found.slice(start, end),
      nextCursor: end < found.length ? String(end) : null,
    })
  }),
]
