import { useCallback, useEffect, useState } from 'react'
import { bookingDetailService } from '../services/bookingDetailService'

// Hook layer (FE-L03): loads one booking (GET /orders/{orderId}) for the details modal.
export function useBookingDetails(orderId) {
  const [booking, setBooking] = useState(null)
  const [status, setStatus] = useState('loading') // 'loading' | 'success' | 'error'
  const [errorMessage, setErrorMessage] = useState(null)
  const [reloadKey, setReloadKey] = useState(0) // bump to load again ("Try again")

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
  }, [orderId, reloadKey])

  const reload = useCallback(() => setReloadKey((key) => key + 1), [])

  return { booking, status, errorMessage, reload }
}
