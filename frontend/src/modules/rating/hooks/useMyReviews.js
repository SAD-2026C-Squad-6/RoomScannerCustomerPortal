import { useCallback, useEffect, useRef, useState } from 'react'
import { reviewService } from '../services/reviewService'

// Hook layer (FE-L03): the customer's own reviews, page by page (`nextCursor` → loadMore() adds the next page).
// Each review gets its `stay`: { providerName, checkIn, checkOut } from the booking with the same bookingRef, or null
// when that booking is not known.   status: 'loading' | 'success' | 'error'

const INITIAL = { items: [], bookings: [], nextCursor: null, status: 'loading', errorMessage: null }

function withStay(review, bookings) {
  const booking = bookings.find(({ bookingRef }) => bookingRef === review.bookingRef)
  const stay = booking
    ? { providerName: booking.providerName, checkIn: booking.checkIn, checkOut: booking.checkOut }
    : null
  return { ...review, stay }
}

export function useMyReviews() {
  const [state, setState] = useState(INITIAL)
  const [isLoadingMore, setIsLoadingMore] = useState(false)
  const [reloadKey, setReloadKey] = useState(0) // bump to load the list again ("Try again")
  const listId = useRef(0) // changes with every new list: a late answer for an older one is dropped

  useEffect(() => {
    const mine = ++listId.current
    setState(INITIAL)
    setIsLoadingMore(false)
    Promise.all([
      reviewService.getMyReviews(),
      reviewService.getMyBookings().catch(() => []), // the reviews still show, only without hotel and dates
    ])
      .then(([page, bookings]) => {
        if (mine !== listId.current) return
        setState({ ...INITIAL, items: page.items, bookings, nextCursor: page.nextCursor ?? null, status: 'success' })
      })
      .catch((error) => mine === listId.current && setState({ ...INITIAL, status: 'error', errorMessage: error.message }))
    return () => {
      listId.current += 1 // leaving the page: drop any answer still on its way
    }
  }, [reloadKey])

  const reload = useCallback(() => setReloadKey((key) => key + 1), [])

  const loadMore = async () => {
    if (!state.nextCursor || isLoadingMore) return
    const mine = listId.current
    setIsLoadingMore(true)
    setState((current) => ({ ...current, errorMessage: null }))
    try {
      const page = await reviewService.getMyReviews({ cursor: state.nextCursor })
      if (mine !== listId.current) return
      setState((current) => ({
        ...current,
        items: [...current.items, ...page.items],
        nextCursor: page.nextCursor ?? null,
      }))
    } catch (error) {
      // The reviews already on screen stay.
      if (mine === listId.current) setState((current) => ({ ...current, errorMessage: error.message }))
    } finally {
      if (mine === listId.current) setIsLoadingMore(false)
    }
  }

  // Only changes the list on the screen; useDeleteReview has already deleted the review.
  const removeFromList = (reviewId) =>
    setState((current) => ({ ...current, items: current.items.filter((review) => review.reviewId !== reviewId) }))

  return {
    reviews: state.items.map((review) => withStay(review, state.bookings)),
    status: state.status,
    errorMessage: state.errorMessage,
    hasMore: state.nextCursor !== null,
    isLoadingMore,
    loadMore,
    reload,
    removeFromList,
  }
}
