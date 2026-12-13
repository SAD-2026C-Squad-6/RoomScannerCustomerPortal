import { HttpResponse } from 'msw'

// The Provider Portal's search rules, used by the mocks of GET /search and GET /providers/{id}/rooms:
// both take the same search fields (External contract §4). Our app never filters by itself.
//
//   City and provider type narrow. Keyword, room types and amenities combine with OR, room by room:
//   a room that matches any of them is kept. A keyword found in the provider's name keeps all its rooms.
//
// Not mocked: PP's scoring (the order here is fixed) and free nights (the dates are only checked).

export const TIMEOUT_KEYWORD = 'timeout'

// An error answer in the contract's shape.
export const error = (status, code, message, details = []) => HttpResponse.json({ code, message, details }, { status })

// 'BUNK,DOUBLE' → ['BUNK', 'DOUBLE']
const list = (value) => (value ? value.split(',') : [])
// The typed keyword as separate lower-case words.
const wordsOf = (params) => (params.get('keyword') ?? '').toLowerCase().split(/\s+/).filter(Boolean)

// Typed words that mean a code. Every other word is looked for in the provider's name.
const TYPE_WORDS = { resort: 'RESORT', hotel: 'HOTEL', motel: 'MOTEL_HOSTEL', hostel: 'MOTEL_HOSTEL', homestay: 'HOMESTAY' }
const FEATURE_WORDS = {
  bunk: 'BUNK', single: 'SINGLE_TWIN', twin: 'SINGLE_TWIN', double: 'DOUBLE',
  wifi: 'FREE_WIFI', kitchen: 'KITCHEN', washing: 'WASHING_MACHINE', pets: 'PETS_ALLOWED',
  bathroom: 'PRIVATE_BATHROOM', conditioning: 'AIR_CONDITIONING', disabled: 'DISABLED_FACILITIES',
}
const IGNORED_WORDS = ['free', 'bed', 'room', 'machine', 'allowed', 'private', 'air', 'facilities']

// The error to answer when the search can't be run; undefined when it is fine.
export function searchError(params) {
  for (const field of ['cityId', 'checkIn', 'checkOut']) {
    if (!params.get(field)) return error(400, 'VALIDATION_FAILED', `${field} is required.`, [{ field, issue: 'required' }])
  }
  if (params.get('checkOut') <= params.get('checkIn')) {
    return error(400, 'VALIDATION_FAILED', 'checkOut must be after checkIn.', [{ field: 'checkOut', issue: 'must_be_after_checkIn' }])
  }
  if (wordsOf(params).includes(TIMEOUT_KEYWORD)) return error(504, 'PARTNER_TIMEOUT', 'Provider Portal did not answer in time.')
}

// Is the provider in the searched city, and of a ticked or typed type (if any)?
export function matchesCityAndType(provider, params) {
  const types = [...list(params.get('providerTypes')), ...wordsOf(params).map((word) => TYPE_WORDS[word]).filter(Boolean)]
  return provider.cityId === params.get('cityId') && (types.length === 0 || types.includes(provider.type))
}

// The provider's rooms that match the search; all of them when nothing was ticked or typed.
export function matchingRooms(provider, params) {
  const words = wordsOf(params)
  const codes = [
    ...list(params.get('roomTypes')),
    ...list(params.get('amenities')),
    ...words.map((word) => FEATURE_WORDS[word]).filter(Boolean),
  ]
  const nameParts = words.filter((word) => !TYPE_WORDS[word] && !FEATURE_WORDS[word] && !IGNORED_WORDS.includes(word))

  const nothingAsked = codes.length === 0 && nameParts.length === 0
  if (nothingAsked || nameParts.some((part) => provider.name.toLowerCase().includes(part))) return provider.roomSummaries
  return provider.roomSummaries.filter((room) => codes.some((code) => room.roomType === code || room.amenities.includes(code)))
}
