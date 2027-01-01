import { useEffect } from 'react'
import { formatDateRange } from '../../../../shared/format/formatDate'
import { formatMoney } from '../../../../shared/format/formatMoney'
import { Button, ErrorBox, Label } from '../../../../shared/ui'
import { useBookingDetails } from '../../hooks/useBookingDetails'
import { paymentLabel, returnPayoutLabel, statusLabel } from '../../constants/BookingStatus'

// "Booking details" modal (wireframe). Loads the full booking itself (useBookingDetails).
// The cancel button is wired by the booking row, so cancelling works the same here and in the list.

function Row({ label, children }) {
  return (
    <div className="flex items-center justify-between gap-4 text-sm">
      <dt className="text-gray-600">{label}</dt>
      <dd className="m-0 text-right font-semibold">{children}</dd>
    </div>
  )
}

export function BookingDetail({ orderId, canCancel, cancellation, onClose }) {
  const { booking, status, errorMessage, reload } = useBookingDetails(orderId)

  useEffect(() => {
    const onKey = (event) => event.key === 'Escape' && onClose()
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [onClose])

  const paid = booking?.paymentStatus === 'SUCCEEDED'
  const payout = booking && returnPayoutLabel(booking.returnPayoutStatus)
  const hasGuests = booking?.adults != null // not in the contract's order yet, shown when the backend sends it

  return (
    <div className="fixed inset-0 z-10 flex items-center justify-center bg-black/40 p-4" onClick={onClose}>
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="booking-detail-title"
        className="flex w-full max-w-md flex-col gap-4 rounded-lg border border-slate-300 bg-white p-6 shadow-xl"
        onClick={(event) => event.stopPropagation()}
      >
        <h2 id="booking-detail-title" className="m-0 border-b border-slate-200 pb-2">
          Booking details
        </h2>

        {status === 'loading' && !booking && <p role="status" className="m-0 text-gray-600">Loading booking…</p>}
        {status === 'error' && <ErrorBox message={errorMessage} onRetry={reload} />}
        {booking && (
          <dl className="m-0 flex flex-col gap-2">
            <Row label="Hotel">{booking.providerName}</Row>
            <Row label="Room">{booking.roomName}</Row>
            <Row label="Dates">{formatDateRange(booking.checkIn, booking.checkOut)}</Row>
            <Row label="Rooms">{`${booking.quantity} ${booking.quantity === 1 ? 'room' : 'rooms'}`}</Row>
            {hasGuests && <Row label="Guests">{`${booking.adults} adults, ${booking.children ?? 0} children`}</Row>}
            <Row label={paid ? 'Total paid' : 'Total'}>{formatMoney(booking.total)}</Row>
            <Row label="Payment status"><Label>{paymentLabel(booking.paymentStatus)}</Label></Row>
            <Row label="Booking status">
              <Label tone={statusLabel(booking.status).tone}>{statusLabel(booking.status).text}</Label>
            </Row>
            {payout && <Row label="Return payout">{payout}</Row>}
          </dl>
        )}

        {cancellation.errorMessage && (
          <p role="alert" className="m-0 rounded-md border-2 border-danger bg-red-50 p-2 text-sm font-semibold text-danger">
            {cancellation.errorMessage}
          </p>
        )}

        <div className="flex justify-end gap-2 border-t border-slate-200 pt-4">
          {canCancel && (
            <Button variant="secondary" onClick={() => cancellation.cancel()} disabled={cancellation.isCancelling || cancellation.isRequested}>
              {cancellation.isRequested ? 'Cancellation requested' : 'Request cancellation'}
            </Button>
          )}
          <Button onClick={onClose} autoFocus>
            Close
          </Button>
        </div>
      </div>
    </div>
  )
}