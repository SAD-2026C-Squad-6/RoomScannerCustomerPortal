import { useState } from 'react'
import { formatDateRange } from '../../../../shared/format/formatDate'
import { Button, Label } from '../../../../shared/ui'
import { useCancelBooking } from '../../hooks/useCancelBooking'
import { BookingDetail } from './BookingDetail'
import { isCancellable, returnPayoutLabel, statusLabel } from '../../constansts/BookingStatus'

// One booking row (wireframe). The buttons depend on the group the row is in:
//   pendingActive → View + Request cancellation    notReviewed → Write review    past → View (or "Reviewed")
// It owns its cancel request (useCancelBooking) and opens the details modal.

export function BookingCard({ booking, group, onWriteReview }) {
  const [detailOpen, setDetailOpen] = useState(false)
  const cancellation = useCancelBooking(booking.orderId)
  const { text, tone } = statusLabel(booking.status)
  const payout = returnPayoutLabel(booking.returnPayoutStatus)
  const canCancel = group === 'pendingActive' && isCancellable(booking)
  const rooms = `${booking.quantity} ${booking.quantity === 1 ? 'room' : 'rooms'}`

  return (
    <li className="list-none">
      <div className="flex flex-col gap-3 rounded-lg border border-slate-300 bg-white p-3 md:flex-row md:items-center md:gap-4">
        <div className="min-w-0 flex-1 md:min-w-44">
          <p className="m-0 font-bold">{booking.providerName}</p>
          <p className="m-0 text-sm text-gray-600">{booking.roomName}</p>
          {payout && <p className="m-0 text-xs text-gray-500">{`Return payout: ${payout}`}</p>}
        </div>

        <p className="m-0 text-sm md:text-center">{formatDateRange(booking.checkIn, booking.checkOut)}</p>
        <p className="m-0 text-sm text-gray-600">{rooms}</p>

        <div className="flex flex-wrap items-center gap-2">
          {cancellation.isRequested ? <Label tone="warning">Cancellation requested</Label> : <Label tone={tone}>{text}</Label>}
          {group === 'past' && booking.reviewId && <Label>Reviewed</Label>}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {group === 'notReviewed' && <Button onClick={() => onWriteReview(booking)}>Write review</Button>}
          {group === 'pendingActive' && (
            <>
              <Button variant="secondary" size="sm" onClick={() => setDetailOpen(true)}>View</Button>
              {cancellation.isRequested ? (
                <Button variant="secondary" size="sm" disabled>Pending</Button>
              ) : (
                canCancel && (
                  <Button variant="secondary" size="sm" onClick={() => cancellation.cancel()} disabled={cancellation.isCancelling}>
                    {cancellation.isCancelling ? 'Requesting…' : 'Request cancellation'}
                  </Button>
                )
              )}
            </>
          )}
          {group === 'past' && !booking.reviewId && (
            <Button variant="secondary" size="sm" onClick={() => setDetailOpen(true)}>View</Button>
          )}
        </div>
      </div>

      {cancellation.errorMessage && !detailOpen && (
        <p role="alert" className="mt-1 mb-0 rounded-md border-2 border-danger bg-red-50 p-2 text-sm font-semibold text-danger">
          {cancellation.errorMessage}
        </p>
      )}

      {detailOpen && (
        <BookingDetail orderId={booking.orderId} canCancel={canCancel} cancellation={cancellation} onClose={() => setDetailOpen(false)} />
      )}
    </li>
  )
}