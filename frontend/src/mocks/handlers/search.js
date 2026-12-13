import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { MOCK_CITIES, MOCK_PROVIDERS } from '../data/searchData'

// Mocks for search (card #45), from the External contract §4: GET /cities and GET /search.
//
// Things to try on the search page:
//   Ho Chi Minh City, no filters → 24 providers: 20, then "Load more providers" for the last 4
//   Hanoi, Viet Tri City or Brisbane → no providers (empty state)
//   keyword "timeout" → 504 PARTNER_TIMEOUT (the Provider Portal did not answer in 5 s)
//
// Filters follow the agreed rule: city and provider type narrow; keyword words, room types and amenities combine
// with OR. Not mocked: PP's scoring (the order here is fixed) and availability (the dates are only checked).

export const TIMEOUT_KEYWORD = 'timeout'

const url = (path) => `${API_BASE_URL}${path}`
const error = (status, code, message, details = []) => HttpResponse.json({ code, message, details }, { status })
const list = (value) => (value ? value.split(',') : [])

function matches(provider, { cityId, words, providerTypes, roomTypes, amenities }) {
  if (provider.cityId !== cityId) return false
  if (providerTypes.length > 0 && !providerTypes.includes(provider.type)) return false
  if (words.length + roomTypes.length + amenities.length === 0) return true

  const text = [provider.name, provider.type, ...provider.roomTypes, ...provider.amenities].join(' ').toLowerCase()
  return (
    words.some((word) => text.includes(word)) ||
    roomTypes.some((code) => provider.roomTypes.includes(code)) ||
    amenities.some((code) => provider.amenities.includes(code))
  )
}

const toResponse = ({ cityId: _cityId, ...provider }) => provider

export const searchHandlers = [
  http.get(url(API_PATHS.search.cities), () => HttpResponse.json({ cities: MOCK_CITIES })),

  http.get(url(API_PATHS.search.search), ({ request }) => {
    const params = new URL(request.url).searchParams
    for (const field of ['cityId', 'checkIn', 'checkOut']) {
      if (!params.get(field)) return error(400, 'VALIDATION_FAILED', `${field} is required.`, [{ field, issue: 'required' }])
    }
    if (params.get('checkOut') <= params.get('checkIn')) {
      return error(400, 'VALIDATION_FAILED', 'checkOut must be after checkIn.', [{ field: 'checkOut', issue: 'must_be_after_checkIn' }])
    }

    const words = (params.get('keyword') ?? '').toLowerCase().split(/\s+/).filter(Boolean)
    if (words.includes(TIMEOUT_KEYWORD)) return error(504, 'PARTNER_TIMEOUT', 'Provider Portal did not answer in time.')

    const found = MOCK_PROVIDERS.filter((provider) =>
      matches(provider, {
        cityId: params.get('cityId'),
        words,
        providerTypes: list(params.get('providerTypes')),
        roomTypes: list(params.get('roomTypes')),
        amenities: list(params.get('amenities')),
      }),
    )

    // The real cursor is opaque; here it is simply the index of the next provider.
    const start = Number(params.get('cursor') ?? 0)
    const end = start + Number(params.get('pageSize') ?? 20)
    return HttpResponse.json({
      providers: found.slice(start, end).map(toResponse),
      nextCursor: end < found.length ? String(end) : null,
    })
  }),
]
