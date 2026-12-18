import { useEffect, useState } from 'react'
import { bookingDetailService } from '../services/bookingDetailService'

// Hook layer (FE-L03): loads one booking (GET /orders/{orderId}) for the details modal.
export function useBookingDetails(orderId) {
  const [booking, setBooking] = useState(null)
  const [status, setStatus] = useState('loading') // 'loading' | 'success' | 'error'
  const [errorMessage, setErrorMessage] = useState(null)

  useEffect(() => {
    let ignore = false
    setStatus('loading')
    bookingDetailService
      .getBooking(orderId)
      .then((body) => {
        if (ignore) return
        setBooking(body)
        setStatus('success')
      })
      .catch((error) => {
        if (ignore) return
        setErrorMessage(error.message)
        setStatus('error')
      })
    return () => {
      ignore = true
    }
  }, [orderId])

  return { booking, status, errorMessage }
}
