import { createBrowserRouter, Navigate } from 'react-router-dom'
import {
  ActivatePage,
  AdminPage,
  EventsPage,
  LoginPage,
  MyBookingsPage,
  NotificationsPage,
  PaymentPage,
  PaymentResultPage,
  PremiumCheckoutPage,
  PremiumPage,
  PremiumResultPage,
  ProfilePage,
  ProviderPage,
  RegisterPage,
  ReviewsPage,
  RoomDetailPage,
  SearchPage,
  SsoResultPage,
} from '../pages'
import { ROUTES } from '../shared/config/routes'
import { AppLayout } from './layout/AppLayout'
import { RequireAdmin, RequireSignedIn } from './security/guards'

// Route config: maps each URL to a page from src/pages. Pages compose modules; guards come from Security config.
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
      { path: ROUTES.room, element: <RoomDetailPage /> },
      { path: ROUTES.events, element: <EventsPage /> },
      { path: ROUTES.premium, element: <PremiumPage /> },
      {
        element: <RequireSignedIn />,
        children: [
          { path: ROUTES.profile, element: <ProfilePage /> },
          {
            path: ROUTES.premiumCheckout,
            element: <PremiumCheckoutPage />,
            handle: { layout: 'task', back: { to: ROUTES.premium, label: 'Back to Premium' } },
          },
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
