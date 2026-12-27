import { useState } from 'react'
import { bookingCancelService } from '../services/bookingCancelService'

// Hook layer (FE-L03): sends one cancellation request and keeps the exact error, so the booking row can show it
// and the customer can try again. "Requested" only means PP has been asked: the booking keeps its status
// until PP answers (the result arrives as a notification and in the next GET /bookings/me).
// `cancellationStatus` is what GET /bookings/me says (7f): REQUESTED while PP hasn't answered, REJECTED when PP
// refused, null otherwise. So a requested cancellation still shows after leaving the page or reloading.

const MESSAGES = {
  CANCELLATION_WINDOW_CLOSED: 'This booking can no longer be cancelled: the stay has started.',
  NOT_CANCELLABLE: 'This booking cannot be cancelled right now.',
}

export function useCancelBooking(orderId, cancellationStatus = null) {
  const [isCancelling, setIsCancelling] = useState(false)
  const [requestedNow, setRequestedNow] = useState(false)
  const [errorMessage, setErrorMessage] = useState(null)

  const cancel = async (reason = null) => {
    setIsCancelling(true)
    setErrorMessage(null)
    try {
      await bookingCancelService.requestCancellation(orderId, reason)
      setRequestedNow(true)
    } catch (error) {
      setErrorMessage(MESSAGES[error.code] ?? error.message)
    } finally {
      setIsCancelling(false)
    }
  }

  const isRequested = requestedNow || cancellationStatus === 'REQUESTED'
  const isRefused = !requestedNow && cancellationStatus === 'REJECTED'
  return { cancel, isCancelling, isRequested, isRefused, errorMessage }
}
