import { useEffect, useRef, useState } from 'react'
import { reviewService } from '../services/reviewService'

// Hook layer (FE-L03): saves the review form, as a new review or as a new version of a saved one.
//   onSaved()                  saved; not called when the customer has already left the page
//   onFieldErrors(details)     400: the form shows the message at the field; gives false when it has no such field
// Any other failure is the `problem` { kind, message }. The form keeps what the customer typed.
//   kind: 'exists' | 'conflict' | 'notAllowed' | 'gone' | 'retry' (pressing Submit again can help)

const NOT_ALLOWED = {
  STAY_NOT_STARTED: 'You can review this stay from your check-in day.',
  BOOKING_CANCELLED: "This booking was cancelled, so it can't be reviewed.",
}
const CANNOT_CHECK = { kind: 'retry', message: "We can't check your booking right now. Please try again." }

function toProblem(error) {
  switch (error.code) {
    case 'REVIEW_EXISTS':
      return { kind: 'exists', message: 'You have already reviewed this stay.' }
    case 'VERSION_CONFLICT':
      return { kind: 'conflict', message: 'This review was changed somewhere else.' }
    case 'REVIEW_NOT_FOUND':
      return { kind: 'gone', message: 'This review no longer exists.' }
    case 'REVIEW_NOT_ELIGIBLE':
    case 'NOT_FOUND': // the booking is not known
      return { kind: 'notAllowed', message: NOT_ALLOWED[error.details[0]?.issue] ?? "This booking can't be reviewed." }
    case 'REVIEW_ELIGIBILITY_UNAVAILABLE':
    case 'PARTNER_TIMEOUT':
      return CANNOT_CHECK
    default:
      return { kind: 'retry', message: error.message }
  }
}

export function useSaveReview({ onSaved, onFieldErrors }) {
  const [isSaving, setIsSaving] = useState(false)
  const [problem, setProblem] = useState(null)
  const isOpen = useRef(false)

  useEffect(() => {
    isOpen.current = true
    return () => {
      isOpen.current = false
    }
  }, [])

  // `body` is the form (toReviewBody). With a `review` it is an edit; the version tells the backend which one was read.
  const save = async ({ review, bookingRef, providerId, body }) => {
    setIsSaving(true)
    setProblem(null)
    try {
      if (review) await reviewService.updateReview(review.reviewId, { version: review.version, ...body })
      else await reviewService.createReview({ providerId, bookingRef, ...body })
      // Not when the customer has already left the page: it would bring them back.
      if (isOpen.current) onSaved()
    } catch (error) {
      const isShownAtField = error.code === 'VALIDATION_FAILED' && onFieldErrors(error.details)
      if (!isShownAtField) setProblem(toProblem(error))
    } finally {
      setIsSaving(false)
    }
  }

  return { save, isSaving, problem }
}
