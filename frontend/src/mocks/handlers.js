import { adminEventHandlers } from './handlers/adminEvents'
import { authHandlers } from './handlers/auth'
import { bookingHandlers } from './handlers/booking'
import { eventHandlers } from './handlers/events'
import { membershipHandlers } from './handlers/membership'
import { notificationHandlers } from './handlers/notifications'
import { paymentHandlers } from './handlers/payment'
import { profileHandlers } from './handlers/profile'
import { providerHandlers } from './handlers/provider'
import { reviewHandlers } from './handlers/reviews'
import { searchHandlers } from './handlers/search'

// Mock responses copied from the API contract examples.
// Each module keeps its handlers in its own file under handlers/ (fewer merge conflicts)
// and adds them to the list below.

export const handlers = [
  ...authHandlers,
  ...adminEventHandlers,
  ...profileHandlers,
  ...searchHandlers,
  ...providerHandlers,
  ...bookingHandlers,
  ...paymentHandlers,
  ...membershipHandlers,
  ...reviewHandlers,
  ...eventHandlers,
  ...notificationHandlers,
]
