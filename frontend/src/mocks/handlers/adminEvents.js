import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { MOCK_CITIES } from '../data/searchData'
import { clearMockState, readMockState, writeMockState } from '../mockState'
import { EVENTS } from './events'

// Mocks for the admin's events page (card #134), from the API contract (Internal 5b):
//   GET /admin/events  ·  POST /admin/events  ·  PUT /admin/events/{id}
// They start from the customer event mocks and keep their own copy, which survives a page reload. They don't check the
// role (the mock tokens don't carry it); the route guard and the real backend do. Changes here don't reach the
// customer's events page in the mocks; on the real backend they do.
//   An event named "Mock conflict" answers 409 VERSION_CONFLICT on PUT, to try the "changed meanwhile" message.

const url = (path) => `${API_BASE_URL}${path}`
const STATE = 'adminEvents'
const LIMITS = { name: 200, location: 300, description: 4000 }

const read = () => readMockState(STATE, null) ?? EVENTS.map((event) => ({ ...event, description: event.description ?? '' }))
const save = (events) => writeMockState(STATE, events)
export const resetAdminEventMocks = () => clearMockState(STATE)

const failed = (details) =>
  HttpResponse.json({ code: 'VALIDATION_FAILED', message: 'Some fields are not valid.', details }, { status: 400 })

// The same checks as the backend: required, too_long, unknown_city, must_be_after_startsAt.
function problemsOf(event, required) {
  const details = []
  for (const field of required) {
    if (event[field] == null || String(event[field]).trim() === '') details.push({ field, issue: 'required' })
  }
  for (const [field, max] of Object.entries(LIMITS)) {
    if (typeof event[field] === 'string' && event[field].length > max) details.push({ field, issue: 'too_long' })
  }
  if (event.cityId && !MOCK_CITIES.some((city) => city.cityId === event.cityId)) details.push({ field: 'cityId', issue: 'unknown_city' })
  if (event.startsAt && event.endsAt && Date.parse(event.endsAt) <= Date.parse(event.startsAt)) {
    details.push({ field: 'endsAt', issue: 'must_be_after_startsAt' })
  }
  return details
}

const zoneOf = (cityId) => MOCK_CITIES.find((city) => city.cityId === cityId)?.timeZone

export const adminEventHandlers = [
  // Every event that hasn't ended, cancelled ones too, soonest first. One page: the mocks have few events.
  http.get(url(API_PATHS.admin.events), () => {
    const now = Date.now()
    const items = read()
      .filter((event) => Date.parse(event.endsAt) > now)
      .sort((a, b) => a.startsAt.localeCompare(b.startsAt))
    return HttpResponse.json({ items, nextCursor: null, total: null })
  }),

  http.post(url(API_PATHS.admin.events), async ({ request }) => {
    const body = await request.json()
    const details = problemsOf(body, ['name', 'cityId', 'location', 'startsAt', 'endsAt'])
    if (details.length) return failed(details)
    const created = {
      eventId: `mock-event-${Date.now()}`, version: 1, status: 'PUBLISHED', timeZone: zoneOf(body.cityId),
      name: body.name, cityId: body.cityId, location: body.location, startsAt: body.startsAt, endsAt: body.endsAt,
      description: body.description ?? '',
    }
    save([...read(), created])
    return HttpResponse.json(created, { status: 201 })
  }),

  http.put(url('/admin/events/:eventId'), async ({ params, request }) => {
    const body = await request.json()
    const events = read()
    const found = events.find((event) => event.eventId === params.eventId)
    if (body.version == null) return failed([{ field: 'version', issue: 'required' }])
    if (!found) return HttpResponse.json({ code: 'EVENT_NOT_FOUND', message: 'No such event.', details: [] }, { status: 404 })
    if (found.version !== body.version || found.name === 'Mock conflict') {
      return HttpResponse.json(
        { code: 'VERSION_CONFLICT', message: 'This event was changed elsewhere. Reload it and try again.', details: [] },
        { status: 409 },
      )
    }
    const { version: _version, ...changes } = body
    const edited = { ...found, ...changes }
    const details = problemsOf(edited, [])
    if (details.length) return failed(details)
    const saved = { ...edited, timeZone: zoneOf(edited.cityId), version: found.version + 1 }
    save(events.map((event) => (event.eventId === saved.eventId ? saved : event)))
    return HttpResponse.json(saved)
  }),
]
