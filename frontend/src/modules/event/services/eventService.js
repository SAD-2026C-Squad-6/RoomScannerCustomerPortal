import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): the Event module's backend calls. No React, no state.

// The filters as the query string of GET /events (Internal contract 5b). Only the filled ones are sent.
// `fromDate` is the day the customer picked ('YYYY-MM-DD'). The backend wants a moment, so it becomes 00:00 of that
// day in the browser's time zone. Without it, the backend starts from now.
export function toEventParams({ cityId, fromDate }, cursor = null) {
  const params = {}
  if (cityId) params.cityId = cityId
  if (fromDate) params.from = new Date(`${fromDate}T00:00`).toISOString()
  if (cursor) params.cursor = cursor
  return params
}

export const eventService = {
  // GET /events → { items: [event], nextCursor, total }. `total` is always null on the real backend.
  getEvents: (filters, { cursor = null } = {}) =>
    httpClient.get(API_PATHS.events.list, { params: toEventParams(filters, cursor) }),

  // GET /events/favorites → the same shape. This call has no filters.
  getFavorites: ({ cursor = null } = {}) =>
    httpClient.get(API_PATHS.events.favorites, { params: toEventParams({}, cursor) }),

  // POST /events/{eventId}/favorite → { favoriteId, eventId, favoritedAt, notifyAt }
  addFavorite: (eventId) => httpClient.post(API_PATHS.events.favorite(eventId)),

  // DELETE /events/{eventId}/favorite → 204
  removeFavorite: (eventId) => httpClient.delete(API_PATHS.events.favorite(eventId)),

  // GET /cities → { cities: [{ cityId, name, countryCode, timeZone }] }
  getCities: () => httpClient.get(API_PATHS.search.cities).then((body) => body.cities),
}
