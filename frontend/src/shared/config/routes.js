import { generatePath } from 'react-router-dom'

// Browser routes. The three result pages are fixed by the API contract,
// because Stripe and the backend send the browser back to them.

export const ROUTES = {
  home: '/',
  login: '/login',
  register: '/register',
  activate: '/activate',
  ssoResult: '/auth/sso/result',
  profile: '/profile',
  search: '/search',
  provider: '/providers/:providerId',
  room: '/providers/:providerId/rooms/:roomId',
  myBookings: '/bookings',
  payment: '/payment',
  paymentResult: '/payment/result',
  premium: '/premium',
  premiumCheckout: '/premium/checkout',
  premiumResult: '/premium/result',
  events: '/events',
  notifications: '/notifications',
  reviews: '/reviews',
  admin: '/admin',
}

// Link builders: use these in <Link to={…}> and navigate(…), never a pattern such as ':providerId'.
export const toProvider = (providerId) => generatePath(ROUTES.provider, { providerId })
export const toRoom = (providerId, roomId) => generatePath(ROUTES.room, { providerId, roomId })
export const toPaymentResult = (orderId) => `${ROUTES.paymentResult}?${new URLSearchParams({ orderId })}`
