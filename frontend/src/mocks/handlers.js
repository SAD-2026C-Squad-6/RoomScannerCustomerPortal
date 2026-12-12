import { authHandlers } from './handlers/auth'
import { membershipHandlers } from './handlers/membership'
import { paymentHandlers } from './handlers/payment'
import { profileHandlers } from './handlers/profile'

// Mock responses copied from the API contract examples.
// Each module keeps its handlers in its own file under handlers/ (fewer merge conflicts)
// and adds them to the list below.

export const handlers = [...authHandlers, ...profileHandlers, ...paymentHandlers, ...membershipHandlers]
