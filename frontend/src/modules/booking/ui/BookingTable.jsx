import { useNavigate } from 'react-router-dom'
import { toNewReview } from '../../../shared/config/routes'
import { ErrorBox, PageHeader } from '../../../shared/ui'
import { useMyBookings } from '../hooks/useMyBookings'
import { BookingCard } from './my-bookings/BookingCard'

// "My bookings": the three groups of the wireframe, one BookingCard per booking.
// The backend does the grouping (GET /bookings/me); this only shows it.

const GROUPS = [
  { key: 'pendingActive', title: 'Pending and Active', empty: 'No pending or active bookings.' },
  { key: 'notReviewed', title: 'Not Reviewed', empty: 'No stays waiting for your review.' },
  { key: 'past', title: 'Past', empty: 'No past bookings.' },
]

function BookingGroup({ title, empty, group, bookings, onWriteReview, onCancelRequested }) {
  return (
    <section aria-label={title} className="rounded-2xl border border-slate-200 bg-white p-6 shadow-[0_1px_3px_rgb(0_0_0/0.05)] md:p-8">
      <div className="mb-4 flex items-baseline justify-between gap-3">
        <h2 className="m-0">{title}</h2>
        <span className="text-sm text-gray-600">{`${bookings.length} ${bookings.length === 1 ? 'booking' : 'bookings'}`}</span>
      </div>
      {bookings.length === 0 ? (
        <p className="m-0 rounded-xl border border-dashed border-slate-300 bg-gray-50 p-5 text-center text-sm text-gray-600">{empty}</p>
      ) : (
        <ul className="m-0 flex flex-col gap-3 p-0">
          {bookings.map((booking) => (
            <BookingCard
              key={booking.orderId}
              booking={booking}
              group={group}
              onWriteReview={onWriteReview}
              onCancelRequested={onCancelRequested}
            />
          ))}
        </ul>
      )}
    </section>
  )
}

export function BookingTable() {
  const navigate = useNavigate()
  const { groups, status, errorMessage, reload } = useMyBookings()
  // The review form belongs to the Rating module: this only opens its page.
  const writeReview = (booking) => navigate(toNewReview(booking.bookingRef))

  return (
    <section aria-label="My bookings" className="mx-auto flex max-w-5xl flex-col gap-6">
      <PageHeader eyebrow="Account" title="My bookings" description="Your stays, cancellations and reviews." />

      {status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading your bookings…</p>}
      {status === 'error' && <ErrorBox message={errorMessage} onRetry={reload} />}
      {status === 'success' &&
        GROUPS.map(({ key, title, empty }) => (
          <BookingGroup
            key={key}
            title={title}
            empty={empty}
            group={key}
            bookings={groups[key]}
            onWriteReview={writeReview}
            onCancelRequested={reload}
          />
        ))}
    </section>
  )
}