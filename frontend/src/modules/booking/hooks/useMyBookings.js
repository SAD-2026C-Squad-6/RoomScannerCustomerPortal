import { useCallback, useEffect, useRef, useState } from 'react'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { myBookingsService } from '../services/myBookingsService'
import { countBookingNotices } from './bookingNotices'

// Hook layer (FE-L03): loads "My bookings" (already grouped by the backend) and reloads it when a new
// booking notification arrives (shared state, read only). The list is local state: fetched on each visit.

const EMPTY = { pendingActive: [], notReviewed: [], past: [] }

export function useMyBookings() {
  const [groups, setGroups] = useState(EMPTY)
  const [status, setStatus] = useState('loading') // 'loading' | 'success' | 'error'
  const [errorMessage, setErrorMessage] = useState(null)
  const noticeCount = useNotificationStore(countBookingNotices)
  const requestId = useRef(0) // only the newest request may write the result

  const load = useCallback(async () => {
    const mine = ++requestId.current
    try {
      const body = await myBookingsService.getMyBookings()
      if (mine !== requestId.current) return
      setGroups({ ...EMPTY, ...body })
      setStatus('success')
      setErrorMessage(null)
    } catch (error) {
      if (mine !== requestId.current) return
      setStatus('error')
      setErrorMessage(error.message)
    }
  }, [])

  useEffect(() => {
    load()
    return () => {
      requestId.current += 1 // leaving the page: drop any answer still on its way
    }
  }, [load, noticeCount])

  return { groups, status, errorMessage, reload: load }
}
