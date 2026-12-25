import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'

// Mocks for regional events (card #46), from the API contract (Internal 5b):
//   GET /events  ·  GET /events/favorites  ·  POST and DELETE /events/{id}/favorite
//
// Answers as for a Premium customer. To see "Premium required", set isPremium to false below,
// or call setMockPremium(false) in a test. The notification mocks follow the same switch.
// Favourites are kept in memory: a page reload starts again with one favourite.

const url = (path) => `${API_BASE_URL}${path}`
const error = (status, code, message) => HttpResponse.json({ code, message, details: [] }, { status })

// A moment this many days from today, in UTC, so the events are always in the future.
function daysFromNow(days, time) {
  const date = new Date(Date.now() + days * 86_400_000).toISOString().slice(0, 10)
  return `${date}T${time}:00Z`
}

const event = (fields) => ({ version: 1, status: 'PUBLISHED', ...fields })

// Soonest first, like the backend.
export const EVENTS = [
  event({
    // Starts at 20:00 UTC: already the next day in Sydney. Good for checking the city time zone.
    eventId: 'mock-event-jazz', name: 'Sydney Harbour Jazz Festival', cityId: 'AU-SYD', timeZone: 'Australia/Sydney',
    location: 'Circular Quay, Sydney', startsAt: daysFromNow(30, '20:00'), endsAt: daysFromNow(33, '08:00'),
    description: 'Three-day jazz showcase along Circular Quay and the harbourfront.',
  }),
  event({
    eventId: 'mock-event-design', name: 'Melbourne Design Fair', cityId: 'AU-MEL', timeZone: 'Australia/Melbourne',
    location: 'Federation Square, Melbourne', startsAt: daysFromNow(75, '00:00'), endsAt: daysFromNow(78, '07:00'),
    description: 'Furniture, lighting and graphic design from local studios.',
  }),
  event({
    eventId: 'mock-event-hung-kings', name: "Hùng King's Temple Festival", cityId: 'VN-VTR', timeZone: 'Asia/Ho_Chi_Minh',
    location: 'Hùng Temple, Phú Thọ', startsAt: daysFromNow(120, '01:00'), endsAt: daysFromNow(122, '10:00'),
    description: 'Annual commemoration of the Hùng Kings.',
  }),
  event({
    eventId: 'mock-event-vivid', name: 'Vivid Lights', cityId: 'AU-SYD', timeZone: 'Australia/Sydney',
    location: 'Sydney Opera House', startsAt: daysFromNow(160, '08:00'), endsAt: daysFromNow(162, '12:00'),
    description: 'Light installations and projections around the harbour.',
  }),
]

let isPremium = true
let favorites = new Map() // eventId → the answer of POST /events/{id}/favorite

export const setMockPremium = (value) => {
  isPremium = value
}
export const isMockPremium = () => isPremium

export function resetEventMocks() {
  isPremium = true
  favorites = new Map()
  addFavorite(EVENTS[2])
}

// The notice is due two months and a day before the start, or now when that day has passed.
// (The backend works this out in the city's time zone; here UTC is close enough.)
function addFavorite({ eventId, startsAt }) {
  const now = new Date().toISOString()
  const due = new Date(startsAt)
  due.setUTCMonth(due.getUTCMonth() - 2)
  due.setUTCDate(due.getUTCDate() - 1)
  const notifyAt = due.toISOString() > now ? due.toISOString() : now
  favorites.set(eventId, { favoriteId: `mock-favorite-${eventId}`, eventId, favoritedAt: now, notifyAt })
}

const premiumRequired = () => error(403, 'PREMIUM_REQUIRED', 'Premium is required to view regional events.')

function pageOf(events) {
  const items = events.map((item) => ({ ...item, isFavorite: favorites.has(item.eventId) }))
  return HttpResponse.json({ items, nextCursor: null, total: items.length })
}

resetEventMocks()

export const eventHandlers = [
  // An event stays in the list until it has ended, so one that is on right now still shows.
  http.get(url(API_PATHS.events.list), ({ request }) => {
    if (!isPremium) return premiumRequired()
    const search = new URL(request.url).searchParams
    const cityId = search.get('cityId')
    const from = Date.parse(search.get('from') ?? new Date().toISOString())
    return pageOf(EVENTS.filter((item) => (!cityId || item.cityId === cityId) && Date.parse(item.endsAt) > from))
  }),

  http.get(url(API_PATHS.events.favorites), () => {
    if (!isPremium) return premiumRequired()
    return pageOf(EVENTS.filter((item) => favorites.has(item.eventId)))
  }),

  http.post(url('/events/:eventId/favorite'), ({ params }) => {
    if (!isPremium) return premiumRequired()
    const found = EVENTS.find((item) => item.eventId === params.eventId)
    if (!found) return error(404, 'EVENT_NOT_FOUND', 'This event is no longer available.')

    const isNew = !favorites.has(found.eventId)
    if (isNew) addFavorite(found)
    return HttpResponse.json(favorites.get(found.eventId), { status: isNew ? 201 : 200 })
  }),

  // Works without Premium too, so a page opened before Premium ended can still remove a favourite (PR #57).
  http.delete(url('/events/:eventId/favorite'), ({ params }) => {
    favorites.delete(params.eventId)
    return new HttpResponse(null, { status: 204 })
  }),
]
