import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): GET /bookings/me → { pendingActive: [], notReviewed: [], past: [] } (BookingSummary lists).
export const myBookingsService = {
  getMyBookings: () => httpClient.get(API_PATHS.bookings.mine),
}