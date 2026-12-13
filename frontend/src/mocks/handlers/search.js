import { http, HttpResponse } from "msw";
import { API_BASE_URL, API_PATHS } from "../../shared/config/apiPaths";
import { MOCK_CITIES, MOCK_PROVIDERS } from "../data/searchData";

// Mocks for search (card #45), from the API contract (§4): GET /cities and GET /search.
//
// GET /search always answers with the same 6 providers: NO filtering happens here yet.
// It does read every query parameter the real backend will get and prints them, so you can check
// in the browser console that the UI sends what you picked. When the real endpoint exists, set
// VITE_USE_MOCKS=false (or delete this file): the service and hooks need no change.

const url = (path) => `${API_BASE_URL}${path}`
const list = (value) => (value ? value.split(',') : [])

function logSearch(params) {
    if (import.meta.env.MODE === 'test') return
    const shown = (items) => (items.length > 0 ? items.join(', ') : '(none)')
    console.info(
    [
      '[MOCK GET /search] MOCK DATA: the filters are not applied, the 6 mock providers always come back.',
      `  city     : ${params.get('cityId') ?? '(none)'}`,
      `  keyword  : ${params.get('keyword') ? `"${params.get('keyword')}"` : '(empty)'}`,
      `  stay     : ${params.get('checkIn')} to ${params.get('checkOut')}`,
      `  type     : ${shown(list(params.get('providerTypes')))}`,
      `  roomTypes: ${shown(list(params.get('roomTypes')))}`,
      `  amenities: ${shown(list(params.get('amenities')))}`,
      `  cursor   : ${params.get('cursor') ?? '(first page)'}`,
    ].join('\n'),
  )
}

export const searchHandlers = [
    http.get(url(API_PATHS.search.cities), () => HttpResponse.json({ cities: MOCK_CITIES })),
    
    http.get(url(API_PATHS.search.search), ({ request }) => {
    const params = new URL(request.url).searchParams
    if (!params.get('cityId')) {
      return HttpResponse.json(
        { code: 'VALIDATION_FAILED', message: 'cityId is required.', details: [{ field: 'cityId', issue: 'required' }] },
        { status: 400 },
      )
    }
    logSearch(params)
    return HttpResponse.json({ providers: MOCK_PROVIDERS, nextCursor: null })
  }),
]
