import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): the Rating module's backend calls. No React, no state.
export const reviewService = {
  // GET /reviews/me → { items: [review], nextCursor, total }: 20 per page, newest first.
  // `total` can be null, and a page can have fewer than 20: only `nextCursor` says if there is more.
  getMyReviews: ({ cursor = null } = {}) =>
    httpClient.get(API_PATHS.reviews.mine, { params: cursor ? { cursor } : {} }),

  // GET /bookings/me → every booking of the customer in one list; the backend sends them in groups.
  // A review only has a `bookingRef`: the hotel's name and the stay dates are in the booking.
  getMyBookings: () => httpClient.get(API_PATHS.bookings.mine).then((groups) => Object.values(groups).flat()),

  // DELETE /reviews/{reviewId} → 204
  deleteReview: (reviewId) => httpClient.delete(API_PATHS.reviews.byId(reviewId)),
}
