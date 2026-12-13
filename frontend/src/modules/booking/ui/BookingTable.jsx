import { useNavigate } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { Button } from '../../../shared/ui'
import { useMyBookings } from '../hooks/useMyBookings'
import { BookingCard } from './my-booking/BookingCard'

// "My bookings": the three groups of the wireframe, one BookingCard per booking.
// The backend does the grouping (GET /bookings/me); this only shows it.

const GROUPS = [
  { key: 'pendingActive', title: 'Pending and Active', empty: 'No pending or active bookings.' },
  { key: 'notReviewed', title: 'Not Reviewed', empty: 'No stays waiting for your review.' },
  { key: 'past', title: 'Past', empty: 'No past bookings.' },
]

function BookingGroup({ title, empty, group, bookings, onWriteReview }) {
  return (
    <section aria-label={title} className="rounded-lg border border-slate-300 bg-white p-5">
      <h2 className="mt-0 mb-3">{title}</h2>
      {bookings.length === 0 ? (
        <p className="m-0 rounded-md border border-dashed border-slate-300 p-4 text-center text-sm text-gray-600">{empty}</p>
      ) : (
        <ul className="m-0 flex flex-col gap-2 p-0">
          {bookings.map((booking) => (
            <BookingCard key={booking.orderId} booking={booking} group={group} onWriteReview={onWriteReview} />
          ))}
        </ul>
      )}
    </section>
  )
}

export function BookingTable() {
  const navigate = useNavigate()
  const { groups, status, errorMessage, reload } = useMyBookings()
  // The review form belongs to the Rating module; until it has a route of its own, go to the reviews page.
  const writeReview = () => navigate(ROUTES.reviews)

  return (
    <section aria-label="My bookings" className="flex max-w-4xl flex-col gap-5">
      <h1 className="m-0">My bookings</h1>

      {status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading your bookings…</p>}
      {status === 'error' && (
        <div role="alert" className="flex flex-col items-start gap-3 rounded-lg border border-danger p-4 text-danger">
          <span>{errorMessage}</span>
          <Button variant="secondary" size="sm" onClick={reload}>Try again</Button>
        </div>
      )}
      {status === 'success' &&
        GROUPS.map(({ key, title, empty }) => (
          <BookingGroup key={key} title={title} empty={empty} group={key} bookings={groups[key]} onWriteReview={writeReview} />
        ))}
    </section>
  )
}