import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { MOCK_CITIES, MOCK_PROVIDERS } from '../data/searchData'

// Mocks for search (card #45), from the External contract §4: GET /cities and GET /search.
//
// Things to try on the search page:
//   Ho Chi Minh City, no filters → 44 providers in three pages: 20, 20 and 4
//   Brisbane → no providers (empty state)
//   keyword "timeout" → 504 PARTNER_TIMEOUT (the Provider Portal did not answer in 5 s)
//
//   keyword "he" → hotels with "he" in the name; "Single Bed Free WiFi Homestay" → only homestays
//
// The real search runs in the Provider Portal; this only imitates it, so the page can be tested.
// City and provider type (ticked or typed) narrow; names, room types and amenities combine with OR. Not mocked: PP's scoring (the order here is fixed) and availability (the dates are only checked).

export const TIMEOUT_KEYWORD = 'timeout'

const url = (path) => `${API_BASE_URL}${path}`
const error = (status, code, message, details = []) => HttpResponse.json({ code, message, details }, { status })
const list = (value) => (value ? value.split(',') : [])

// Typed words that mean a code. Every other word is looked for in the provider's name.
const TYPE_WORDS = { resort: 'RESORT', hotel: 'HOTEL', motel: 'MOTEL_HOSTEL', hostel: 'MOTEL_HOSTEL', homestay: 'HOMESTAY' }
const FEATURE_WORDS = {
  bunk: 'BUNK', single: 'SINGLE_TWIN', twin: 'SINGLE_TWIN', double: 'DOUBLE',
  wifi: 'FREE_WIFI', kitchen: 'KITCHEN', washing: 'WASHING_MACHINE', pets: 'PETS_ALLOWED',
}
const IGNORED_WORDS = ['free', 'bed', 'room', 'machine', 'allowed']

function findProviders({ cityId, words, providerTypes, features }) {
  const types = [...providerTypes, ...words.map((word) => TYPE_WORDS[word]).filter(Boolean)]
  const codes = [...features, ...words.map((word) => FEATURE_WORDS[word]).filter(Boolean)]
  const nameParts = words.filter((word) => !TYPE_WORDS[word] && !FEATURE_WORDS[word] && !IGNORED_WORDS.includes(word))

  return MOCK_PROVIDERS.filter((provider) => {
    if (provider.cityId !== cityId) return false
    if (types.length > 0 && !types.includes(provider.type)) return false
    if (codes.length === 0 && nameParts.length === 0) return true
    return (
      codes.some((code) => provider.roomTypes.includes(code) || provider.amenities.includes(code)) ||
      nameParts.some((part) => provider.name.toLowerCase().includes(part))
    )
  })
}

const toResponse = ({ cityId: _cityId, rating: _rating, ...provider }) => provider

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

    const found = findProviders({
      cityId: params.get('cityId'),
      words,
      providerTypes: list(params.get('providerTypes')),
      features: [...list(params.get('roomTypes')), ...list(params.get('amenities'))],
    })

    // The real cursor is opaque; here it is simply the index of the next provider.
    const start = Number(params.get('cursor') ?? 0)
    const end = start + Number(params.get('pageSize') ?? 20)
    return HttpResponse.json({
      providers: found.slice(start, end).map(toResponse),
      nextCursor: end < found.length ? String(end) : null,
    })
  }),
]
