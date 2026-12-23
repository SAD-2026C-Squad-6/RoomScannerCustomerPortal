import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): GET /orders/{orderId} → the order with its paymentStatus.
export const paymentStatusService = {
  getOrder: (orderId) => httpClient.get(API_PATHS.orders.byId(orderId)),
}
