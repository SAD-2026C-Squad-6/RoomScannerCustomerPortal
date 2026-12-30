import { useCallback, useEffect, useState } from 'react'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { bookingDetailService } from '../services/bookingDetailService'
import { countNoticesOf } from './bookingNotices'

// Hook layer (FE-L03): loads one booking (GET /orders/{orderId}) for the details modal, and again when a notice about this
// booking arrives while the modal is open. The booking on screen stays until the new answer is in.
export function useBookingDetails(orderId) {
  const [booking, setBooking] = useState(null)
  const [status, setStatus] = useState('loading') // 'loading' | 'success' | 'error'
  const [errorMessage, setErrorMessage] = useState(null)
  const [reloadKey, setReloadKey] = useState(0) // bump to load again ("Try again")
  const noticeCount = useNotificationStore(countNoticesOf(orderId))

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
  }, [orderId, reloadKey, noticeCount])

  const reload = useCallback(() => setReloadKey((key) => key + 1), [])

  return { booking, status, errorMessage, reload }
}
