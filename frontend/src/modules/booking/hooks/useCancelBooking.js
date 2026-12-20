import { useState } from 'react'
import { bookingCancelService } from '../services/bookingCancelService'

// Hook layer (FE-L03): sends one cancellation request and keeps the exact error, so the booking row can show it
// and the customer can try again. "Requested" only means PP has been asked: the booking keeps its status
// until PP answers (the result arrives as a notification and in the next GET /bookings/me).

const MESSAGES = {
  CANCELLATION_WINDOW_CLOSED: 'This booking can no longer be cancelled: the stay has started.',
  NOT_CANCELLABLE: 'This booking cannot be cancelled right now.',
}

export function useCancelBooking(orderId) {
  const [isCancelling, setIsCancelling] = useState(false)
  const [isRequested, setIsRequested] = useState(false)
  const [errorMessage, setErrorMessage] = useState(null)

  const cancel = async (reason = null) => {
    setIsCancelling(true)
    setErrorMessage(null)
    try {
      await bookingCancelService.requestCancellation(orderId, reason)
      setIsRequested(true)
    } catch (error) {
      setErrorMessage(MESSAGES[error.code] ?? error.message)
    } finally {
      setIsCancelling(false)
    }
  }

  return { cancel, isCancelling, isRequested, errorMessage }
}
