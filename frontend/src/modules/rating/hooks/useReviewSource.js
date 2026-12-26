import { useCallback, useEffect, useState } from 'react'
import { reviewService } from '../services/reviewService'
import { findBooking, stayOf } from '../utils/stay'

// Hook layer (FE-L03): what the review form is about.
//   { bookingRef }  write: the stay to review, only when it is in "Not Reviewed"
//   { reviewId }    edit: the saved review with its newest version, always from the backend
// status: 'loading' | 'success' | 'notFound' | 'error'

const INITIAL = { status: 'loading', stay: null, providerId: null, review: null, errorMessage: null }

async function loadBooking(bookingRef) {
  const booking = findBooking(await reviewService.getStaysToReview(), bookingRef)
  if (!booking) return { status: 'notFound' }
  return { status: 'success', stay: stayOf(booking), providerId: booking.providerId }
}

// There is no call for one review, so this goes through the list, page by page, until it is found.
async function findReview(reviewId, isStillNeeded) {
  let cursor = null
  do {
    const page = await reviewService.getMyReviews({ cursor })
    const review = page.items.find((item) => item.reviewId === reviewId)
    if (review) return review
    cursor = page.nextCursor
  } while (cursor && isStillNeeded())
  return null
}

async function loadReview(reviewId, isStillNeeded) {
  const [review, bookings] = await Promise.all([
    findReview(reviewId, isStillNeeded),
    reviewService.getMyBookings().catch(() => []), // the review can be edited without its hotel and dates
  ])
  if (!review) return { status: 'notFound' }
  return { status: 'success', stay: stayOf(findBooking(bookings, review.bookingRef)), review }
}

export function useReviewSource({ bookingRef, reviewId }) {
  const [answer, setAnswer] = useState({ request: null, ...INITIAL })
  const [reloadKey, setReloadKey] = useState(0) // bump to load again ("Try again", "Load the latest version")
  const request = `${reviewId ?? ''}|${bookingRef ?? ''}|${reloadKey}`

  useEffect(() => {
    let isCurrent = true
    const loading = reviewId ? loadReview(reviewId, () => isCurrent) : loadBooking(bookingRef)
    loading
      .then((found) => isCurrent && setAnswer({ request, ...INITIAL, ...found }))
      .catch((error) => isCurrent && setAnswer({ request, ...INITIAL, status: 'error', errorMessage: error.message }))
    return () => {
      isCurrent = false // another review, or leaving the page: drop the answer
    }
  }, [bookingRef, reviewId, request])

  const reload = useCallback(() => setReloadKey((key) => key + 1), [])

  // An answer to an earlier request does not count: the new one is still loading.
  const { status, stay, providerId, review, errorMessage } = answer.request === request ? answer : INITIAL
  return { status, stay, providerId, review, errorMessage, reload }
}
