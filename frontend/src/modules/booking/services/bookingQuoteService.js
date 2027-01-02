import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): POST /orders asks the backend for the Provider Portal's quote and creates a DRAFT order.
// Request:  { providerId, roomId, checkIn, checkOut, quantity, adults, children, guestName, cityId? }
// Response: { orderId, status: 'DRAFT', providerName, roomName, nights, price: { subtotal, discount, total }, expiresAt, … }
// 409 INSUFFICIENT_AVAILABILITY · 400 VALIDATION_FAILED · 504 PARTNER_TIMEOUT
export const bookingQuoteService = {
  createDraftOrder: (stay) => httpClient.post(API_PATHS.orders.create, stay),
}