import { http, HttpResponse } from 'msw'
import { API_BASE_URL, API_PATHS } from '../shared/config/apiPaths'
import { searchHandlers } from './handlers/search'
import { providerHandlers } from './handlers/provider'
import { bookingHandlers } from './handlers/booking'
import { eventHandlers } from './handlers/events'
import { membershipHandlers } from './handlers/membership'
import { notificationHandlers } from './handlers/notifications'
import { paymentHandlers } from './handlers/payment'
import { reviewHandlers } from './handlers/reviews'

// Mock responses copied from the API contract examples.
// Each module keeps its handlers in its own file under handlers/ (fewer merge conflicts)
// and adds them to the list below.

const url = (path) => `${API_BASE_URL}${path}`

export const handlers = [
  http.post(url(API_PATHS.auth.login), async ({ request }) => {
    const { identifier, password } = await request.json()
    if (identifier === 'locked@example.com') {
      return HttpResponse.json(
        { code: 'ACCOUNT_LOCKED', message: 'Account locked for 60 seconds.', details: [] },
        { status: 423, headers: { 'Retry-After': '60' } },
      )
    }
    if (!password) {
      return HttpResponse.json(
        { code: 'VALIDATION_FAILED', message: 'Password is required.', details: [{ field: 'password', issue: 'required' }] },
        { status: 400 },
      )
    }
    return HttpResponse.json({
      accessToken: 'mock-access-token',
      tokenType: 'Bearer',
      expiresIn: 900,
      refreshToken: 'mock-refresh-token',
      role: 'CUSTOMER',
    })
  }),

  http.post(url(API_PATHS.auth.refresh), () =>
    HttpResponse.json({
      accessToken: 'mock-access-token-2',
      tokenType: 'Bearer',
      expiresIn: 900,
      refreshToken: 'mock-refresh-token-2',
      role: 'CUSTOMER',
    }),
  ),

  http.post(url(API_PATHS.auth.logout), () => new HttpResponse(null, { status: 204 })),

  ...searchHandlers,
  ...providerHandlers,
  ...bookingHandlers,
  ...paymentHandlers,
  ...membershipHandlers,
  ...reviewHandlers,
  ...eventHandlers,
  ...notificationHandlers,
]
