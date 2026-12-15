import { authHandlers } from './handlers/auth'
import { eventHandlers } from './handlers/events'
import { membershipHandlers } from './handlers/membership'
import { notificationHandlers } from './handlers/notifications'
import { paymentHandlers } from './handlers/payment'
import { profileHandlers } from './handlers/profile'
import { reviewHandlers } from './handlers/reviews'

// Mock responses copied from the API contract examples.
// Each module keeps its handlers in its own file under handlers/ (fewer merge conflicts)
// and adds them to the list below.

export const handlers = [
  ...authHandlers,
  ...profileHandlers,
  ...paymentHandlers,
  ...membershipHandlers,
  ...reviewHandlers,
  ...eventHandlers,
  ...notificationHandlers,
]
