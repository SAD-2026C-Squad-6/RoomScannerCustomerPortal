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
  premiumResult: '/premium/result',
  events: '/events',
  notifications: '/notifications',
  reviews: '/reviews',
  admin: '/admin',
}
