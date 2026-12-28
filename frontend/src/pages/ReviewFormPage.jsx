import { useParams, useSearchParams } from 'react-router-dom'
import { ReviewForm } from '../modules/rating'

// Two URLs, one form: /reviews/new?bookingRef=… writes a review, /reviews/:reviewId/edit changes one.
export function ReviewFormPage() {
  const { reviewId } = useParams()
  const [searchParams] = useSearchParams()
  return <ReviewForm reviewId={reviewId} bookingRef={searchParams.get('bookingRef')} />
}
