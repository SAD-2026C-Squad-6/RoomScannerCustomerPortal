import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../../shared/config/apiPaths'
import { clearMockState, readMockState, writeMockState } from '../mockState'
import { hasMockMembership } from './membership'

// Mocks for regional events (card #46), from the API contract (Internal 5b):
//   GET /events  ·  GET /events/favorites  ·  POST and DELETE /events/{id}/favorite
//
// Needs Premium like the real backend: the customer starts as Standard, and buying Premium on the site opens the
// events. A test sets it directly with setMockPremium(true or false). The notification mocks follow the same rule.
// Favourites start with one, and survive a page reload; a new browser tab starts again.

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

let premiumForTest = null // null: ask the membership mock
export const setMockPremium = (value) => {
  premiumForTest = value
}
export const isMockPremium = () => premiumForTest ?? hasMockMembership()

const FAVORITES = 'favorites' // eventId → the answer of POST /events/{id}/favorite
const readFavorites = () => readMockState(FAVORITES, null) ?? { [EVENTS[2].eventId]: favoriteOf(EVENTS[2]) }

// For tests: a Premium customer with the one favourite of the start.
export function resetEventMocks() {
  premiumForTest = true
  clearMockState(FAVORITES)
}

// The notice is due two months and a day before the start, or now when that day has passed.
// (The backend works this out in the city's time zone; here UTC is close enough.)
function favoriteOf({ eventId, startsAt }) {
  const now = new Date().toISOString()
  const due = new Date(startsAt)
  due.setUTCMonth(due.getUTCMonth() - 2)
  due.setUTCDate(due.getUTCDate() - 1)
  const notifyAt = due.toISOString() > now ? due.toISOString() : now
  return { favoriteId: `mock-favorite-${eventId}`, eventId, favoritedAt: now, notifyAt }
}

const premiumRequired = () => error(403, 'PREMIUM_REQUIRED', 'Premium is required to view regional events.')

function pageOf(events) {
  const favorites = readFavorites()
  const items = events.map((item) => ({ ...item, isFavorite: item.eventId in favorites }))
  return HttpResponse.json({ items, nextCursor: null, total: items.length })
}

export const eventHandlers = [
  // An event stays in the list until it has ended, so one that is on right now still shows.
  http.get(url(API_PATHS.events.list), ({ request }) => {
    if (!isMockPremium()) return premiumRequired()
    const search = new URL(request.url).searchParams
    const cityId = search.get('cityId')
    const from = Date.parse(search.get('from') ?? new Date().toISOString())
    return pageOf(EVENTS.filter((item) => (!cityId || item.cityId === cityId) && Date.parse(item.endsAt) > from))
  }),

  http.get(url(API_PATHS.events.favorites), () => {
    if (!isMockPremium()) return premiumRequired()
    const favorites = readFavorites()
    return pageOf(EVENTS.filter((item) => item.eventId in favorites))
  }),

  http.post(url('/events/:eventId/favorite'), ({ params }) => {
    if (!isMockPremium()) return premiumRequired()
    const found = EVENTS.find((item) => item.eventId === params.eventId)
    if (!found) return error(404, 'EVENT_NOT_FOUND', 'This event is no longer available.')

    const favorites = readFavorites()
    const isNew = !(found.eventId in favorites)
    if (isNew) {
      favorites[found.eventId] = favoriteOf(found)
      writeMockState(FAVORITES, favorites)
    }
    return HttpResponse.json(favorites[found.eventId], { status: isNew ? 201 : 200 })
  }),

  // Works without Premium too, so a page opened before Premium ended can still remove a favourite (PR #57).
  http.delete(url('/events/:eventId/favorite'), ({ params }) => {
    const { [params.eventId]: _removed, ...others } = readFavorites()
    writeMockState(FAVORITES, others)
    return new HttpResponse(null, { status: 204 })
  }),
]
