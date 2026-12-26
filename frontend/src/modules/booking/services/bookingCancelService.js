import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): POST /orders/{orderId}/cancel → 202 { orderId, bookingRef, cancellationStatus: 'REQUESTED' }
// 404 ORDER_NOT_FOUND · 409 NOT_CANCELLABLE · 409 CANCELLATION_WINDOW_CLOSED
export const bookingCancelService = {
  requestCancellation: (orderId, reason = null) => httpClient.post(API_PATHS.orders.cancel(orderId), { reason }),
}
