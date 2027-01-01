// URL configs (FE-S02): every backend path lives here, so services never hard-code a URL.
// Paths follow docs/api-contract/Team12_API_Contract_Internal.md.

// Keep it the same-origin `/api` (the Vite proxy in dev, nginx in Docker). The refresh token cookie and the CSRF
// cookie are only sent and readable on the same origin: another host here breaks sign-in after a reload and every write.
export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? '/api'
export const WS_BASE_URL = import.meta.env.VITE_WS_BASE_URL ?? ''

export const API_PATHS = {
  auth: {
    csrf: '/auth/csrf',
    register: '/auth/register',
    activate: '/auth/activate',
    activationResend: '/auth/activation/resend',
    login: '/auth/login',
    refresh: '/auth/refresh',
    logout: '/auth/logout',
    ssoGoogle: '/auth/sso/google',
    ssoSession: '/auth/sso/session',
    ssoRegister: '/auth/sso/register',
  },
  customers: {
    me: '/customers/me',
    avatar: '/customers/me/avatar',
  },
  reference: {
    countries: '/countries',
  },
  search: {
    cities: '/cities',
    search: '/search',
  },
  providers: {
    rooms: (providerId) => `/providers/${encodeURIComponent(providerId)}/rooms`,
    ratingStats: (providerId) => `/providers/${encodeURIComponent(providerId)}/rating-stats`,
  },
  orders: {
    create: '/orders',
    byId: (orderId) => `/orders/${encodeURIComponent(orderId)}`,
    cancel: (orderId) => `/orders/${encodeURIComponent(orderId)}/cancel`,
  },
  bookings: {
    mine: '/bookings/me',
  },
  payments: {
    create: '/payments',
  },
  subscriptions: {
    create: '/subscriptions',
    mine: '/subscriptions/me',
  },
  reviews: {
    create: '/reviews',
    mine: '/reviews/me',
    byId: (reviewId) => `/reviews/${encodeURIComponent(reviewId)}`,
  },
  events: {
    list: '/events',
    favorites: '/events/favorites',
    favorite: (eventId) => `/events/${encodeURIComponent(eventId)}/favorite`,
  },
  admin: {
    events: '/admin/events',
    event: (eventId) => `/admin/events/${encodeURIComponent(eventId)}`,
  },
  notifications: {
    list: '/notifications',
    read: (notificationId) => `/notifications/${encodeURIComponent(notificationId)}/read`,
    socket: '/ws/notifications',
  },
}
