import { createBrowserRouter, Navigate } from 'react-router-dom'
import {
  ActivatePage,
  AdminPage,
  EventDetailPage,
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
  ReviewFormPage,
  ReviewsPage,
  RoomDetailPage,
  SearchPage,
  SsoResultPage,
} from '../pages'
import { ROUTES } from '../shared/config/routes'
import { AppLayout } from './layout/AppLayout'
import { RequireAdmin, RequireSignedIn } from './security/guards'

// Route config: maps each URL to a page from src/pages. Pages compose modules; guards come from Security config.
// `handle.layout` picks the header (#44 §2.1): 'main' (default), 'task' (with a back link), 'account' or 'admin'.

const account = { layout: 'account' }
const task = (to, label) => ({ layout: 'task', back: { to, label } })

export const router = createBrowserRouter([
  {
    element: <AppLayout />,
    children: [
      { path: ROUTES.home, element: <Navigate to={ROUTES.search} replace /> },
      { path: ROUTES.login, element: <LoginPage />, handle: account },
      { path: ROUTES.register, element: <RegisterPage />, handle: account },
      { path: ROUTES.activate, element: <ActivatePage />, handle: account },
      { path: ROUTES.ssoResult, element: <SsoResultPage />, handle: account },
      { path: ROUTES.search, element: <SearchPage /> },
      { path: ROUTES.provider, element: <ProviderPage /> },
      { path: ROUTES.room, element: <RoomDetailPage />, handle: task(ROUTES.search, 'Back to Search') },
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
          { path: ROUTES.events, element: <EventsPage /> },
          { path: ROUTES.event, element: <EventDetailPage /> },
          { path: ROUTES.myBookings, element: <MyBookingsPage /> },
          { path: ROUTES.payment, element: <PaymentPage />, handle: task(ROUTES.search, 'Back to Search') },
          { path: ROUTES.paymentResult, element: <PaymentResultPage />, handle: task(ROUTES.myBookings, 'Back to My bookings') },
          { path: ROUTES.premiumResult, element: <PremiumResultPage />, handle: task(ROUTES.premium, 'Back to Premium') },
          { path: ROUTES.notifications, element: <NotificationsPage /> },
          { path: ROUTES.reviews, element: <ReviewsPage /> },
          { path: ROUTES.newReview, element: <ReviewFormPage />, handle: task(ROUTES.myBookings, 'Back to My bookings') },
          { path: ROUTES.editReview, element: <ReviewFormPage />, handle: task(ROUTES.reviews, 'Back to My reviews') },
          {
            element: <RequireAdmin />,
            children: [{ path: ROUTES.admin, element: <AdminPage />, handle: { layout: 'admin' } }],
          },
        ],
      },
      { path: '*', element: <Navigate to={ROUTES.home} replace /> },
    ],
  },
])
