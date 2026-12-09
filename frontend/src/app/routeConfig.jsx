import { createBrowserRouter, Navigate } from 'react-router-dom'
import { AdminPage } from '../modules/admin'
import { ActivatePage, LoginPage, RegisterPage, SsoResultPage } from '../modules/auth'
import { MyBookingsPage } from '../modules/booking'
import { EventsPage } from '../modules/event'
import { PremiumPage, PremiumResultPage } from '../modules/membership'
import { NotificationsPage } from '../modules/notification'
import { PaymentPage, PaymentResultPage } from '../modules/payment'
import { ProfilePage } from '../modules/profile'
import { ProviderPage } from '../modules/provider'
import { ReviewsPage } from '../modules/rating'
import { RoomPage } from '../modules/room'
import { SearchPage } from '../modules/search'
import { ROUTES } from '../shared/config/routes'
import { AppLayout } from './layout/AppLayout'
import { RequireAdmin, RequireSignedIn } from './security/guards'

// Route config: maps each URL to a page. Pages compose modules; guards come from Security config.
// RequirePremium is ready for the Premium-only pages once they exist.

export const router = createBrowserRouter([
  {
    element: <AppLayout />,
    children: [
      { path: ROUTES.home, element: <Navigate to={ROUTES.search} replace /> },
      { path: ROUTES.login, element: <LoginPage /> },
      { path: ROUTES.register, element: <RegisterPage /> },
      { path: ROUTES.activate, element: <ActivatePage /> },
      { path: ROUTES.ssoResult, element: <SsoResultPage /> },
      { path: ROUTES.search, element: <SearchPage /> },
      { path: ROUTES.provider, element: <ProviderPage /> },
      { path: ROUTES.room, element: <RoomPage /> },
      { path: ROUTES.events, element: <EventsPage /> },
      { path: ROUTES.premium, element: <PremiumPage /> },
      {
        element: <RequireSignedIn />,
        children: [
          { path: ROUTES.profile, element: <ProfilePage /> },
          { path: ROUTES.myBookings, element: <MyBookingsPage /> },
          { path: ROUTES.payment, element: <PaymentPage /> },
          { path: ROUTES.paymentResult, element: <PaymentResultPage /> },
          { path: ROUTES.premiumResult, element: <PremiumResultPage /> },
          { path: ROUTES.notifications, element: <NotificationsPage /> },
          { path: ROUTES.reviews, element: <ReviewsPage /> },
          {
            element: <RequireAdmin />,
            children: [{ path: ROUTES.admin, element: <AdminPage /> }],
          },
        ],
      },
      { path: '*', element: <Navigate to={ROUTES.home} replace /> },
    ],
  },
])
