import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): the Room module's backend call. No React, no state.

export const roomService = {
  // GET /providers/{id}/rooms?cityId=…&checkIn=…&checkOut=… (there is no call for one room)
  // → [{ roomId, name, quantityAvailable, pricePerNight, amenities, images, premiumDiscount }]
  getRooms: (providerId, searchQuery) =>
    httpClient.get(API_PATHS.providers.rooms(providerId), { params: new URLSearchParams(searchQuery) }).then((body) => body.rooms),
}
