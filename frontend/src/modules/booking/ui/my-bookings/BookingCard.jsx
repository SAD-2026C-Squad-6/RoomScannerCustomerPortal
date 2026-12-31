import { useState } from 'react'
import { formatDateRange } from '../../../../shared/format/formatDate'
import { Button, Label } from '../../../../shared/ui'
import { useCancelBooking } from '../../hooks/useCancelBooking'
import { BookingDetail } from './BookingDetail'
import { isCancellable, returnPayoutLabel, statusLabel } from '../../constants/BookingStatus'

// One booking row. Every booking can be viewed; the other button depends on the group the row is in:
//   pendingActive → Request cancellation    notReviewed → Write review    past → none
// It owns its cancel request (useCancelBooking) and opens the details modal.
// onCancelRequested(): loads the list again.

export function BookingCard({ booking, group, onWriteReview, onCancelRequested }) {
  const [detailOpen, setDetailOpen] = useState(false)
  const cancellation = useCancelBooking(booking.orderId, {
    cancellationStatus: booking.cancellationStatus,
    onRequested: onCancelRequested,
  })
  const { text, tone } = statusLabel(booking.status)
  const payout = returnPayoutLabel(booking.returnPayoutStatus)
  const canCancel = group === 'pendingActive' && isCancellable(booking)
  const dates = formatDateRange(booking.checkIn, booking.checkOut)
  const rooms = `${booking.quantity} ${booking.quantity === 1 ? 'room' : 'rooms'}`

  return (
    <li className="list-none">
      {/* From lg up (1024 px), fixed columns so every row lines up: hotel | dates + rooms | status | buttons. */}
      <div className="flex flex-col gap-3 rounded-xl border border-slate-200 bg-white p-4 transition-colors hover:border-gold/60 lg:grid lg:grid-cols-[minmax(0,1fr)_11rem_15rem_12rem] lg:items-center lg:gap-5">
        <div className="min-w-0">
          <p className="m-0 font-heading text-xl leading-tight font-bold text-[var(--rs-heading)]">{booking.providerName}</p>
          <p className="m-0 text-sm text-gray-600">{booking.roomName}</p>
          {payout && <p className="m-0 text-xs text-gray-500">{`Return payout: ${payout}`}</p>}
          {cancellation.isRefused && <p className="m-0 text-xs text-gray-500">The hotel refused the cancellation. The booking stays as it is.</p>}
        </div>

        <div>
          <p className="m-0 text-sm font-semibold whitespace-nowrap">{dates}</p>
          <p className="m-0 text-sm text-gray-600">{rooms}</p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {cancellation.isRequested ? <Label tone="warning">Cancellation requested</Label> : <Label tone={tone}>{text}</Label>}
          {group === 'past' && booking.reviewId && <Label>Reviewed</Label>}
        </div>

        <div className="flex flex-wrap items-center gap-2 lg:flex-col lg:items-stretch">
          {/* The name says which stay: read out one after another, "View" alone doesn't. */}
          <Button variant="secondary" size="sm" aria-label={`View ${booking.providerName}, ${booking.roomName}, ${dates}`} onClick={() => setDetailOpen(true)}>View</Button>
          {group === 'notReviewed' && <Button size="sm" onClick={() => onWriteReview(booking)}>Write review</Button>}
          {cancellation.isRequested && <Button variant="secondary" size="sm" disabled>Pending</Button>}
          {canCancel && !cancellation.isRequested && (
            <Button variant="secondary" size="sm" onClick={() => cancellation.cancel()} disabled={cancellation.isCancelling}>
              {cancellation.isCancelling ? 'Requesting…' : 'Request cancellation'}
            </Button>
          )}
        </div>
      </div>

      {cancellation.errorMessage && !detailOpen && (
        <p role="alert" className="mt-2 mb-0 rounded-xl border border-danger/40 bg-red-50 px-4 py-3 text-sm font-semibold text-danger">
          {cancellation.errorMessage}
        </p>
      )}

      {detailOpen && (
        <BookingDetail orderId={booking.orderId} canCancel={canCancel} cancellation={cancellation} onClose={() => setDetailOpen(false)} />
      )}
    </li>
  )
}
