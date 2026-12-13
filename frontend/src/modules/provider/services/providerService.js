import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): the Provider module's backend calls. No React, no state.

export const providerService = {
  // GET /providers/{id}/rooms?cityId=…&checkIn=…&checkOut=…, plus the search's filters (the same fields as GET /search)
  // → [{ roomId, name, quantityAvailable, pricePerNight, amenities, images, premiumDiscount }]
  getRooms: (providerId, searchQuery) =>
    httpClient.get(API_PATHS.providers.rooms(providerId), { params: new URLSearchParams(searchQuery) }).then((body) => body.rooms),

  // GET /providers/{id}/rating-stats
  // → { overall: { average, count }, subcategories: { service, friendliness, room }, totalReviews, comments, commentsCursor }
  getRatings: (providerId) => httpClient.get(API_PATHS.providers.ratingStats(providerId)),
}
