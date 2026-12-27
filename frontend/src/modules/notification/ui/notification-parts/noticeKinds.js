import { ROUTES } from '../../../../shared/config/routes'

// What each kind of notice is called and where its link goes. An event notice has its link in EventSuggestion.
// A kind that is not here (added to the backend later) shows its title and text only.
export const NOTICE_KINDS = {
  BOOKING: { label: 'Booking', link: { to: ROUTES.myBookings, text: 'View my bookings' } },
  EVENT: { label: 'Event' },
  SUBSCRIPTION: { label: 'Membership', link: { to: ROUTES.premium, text: 'View Premium' } },
}
