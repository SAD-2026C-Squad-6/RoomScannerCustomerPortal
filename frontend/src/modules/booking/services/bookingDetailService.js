import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): GET /orders/{orderId} → one booking + paymentStatus, failureReason, expiresAt. 404 ORDER_NOT_FOUND
export const bookingDetailService = {
  getBooking: (orderId) => httpClient.get(API_PATHS.orders.byId(orderId)),
}