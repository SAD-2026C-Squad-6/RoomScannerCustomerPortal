import { formatDateRange } from '../../../shared/format/formatDate'
import { ErrorBox } from '../../../shared/ui'
import { useReviewSource } from '../hooks/useReviewSource'
import { ReviewFields } from './review-form/ReviewFields'
import { SaveProblem } from './review-form/SaveProblem'

// "Write a review" (`bookingRef`) and "Edit review" (`reviewId`), wireframe §08.
// This component loads what the review is about; ReviewFields is the form itself.

const NOT_FOUND = {
  write: { kind: 'notAllowed', message: "This booking can't be reviewed." },
  edit: { kind: 'gone', message: 'This review no longer exists.' },
}

export function ReviewForm({ bookingRef, reviewId }) {
  const { status, stay, providerId, review, errorMessage, reload } = useReviewSource({ bookingRef, reviewId })
  const title = reviewId ? 'Edit review' : 'Write a review'

  return (
    <section aria-label={title} className="flex max-w-3xl flex-col gap-5">
      <div className="flex flex-col gap-1">
        <h1 className="m-0">{title}</h1>
        {stay && (
          <>
            <p className="m-0 text-lg font-bold">{stay.providerName}</p>
            <p className="m-0 text-gray-600">{`Stay dates: ${formatDateRange(stay.checkIn, stay.checkOut)}`}</p>
          </>
        )}
      </div>

      {status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading…</p>}
      {status === 'error' && <ErrorBox message={errorMessage} onRetry={reload} />}
      {status === 'notFound' && <SaveProblem problem={reviewId ? NOT_FOUND.edit : NOT_FOUND.write} />}
      {status === 'success' && (
        <ReviewFields review={review} bookingRef={bookingRef} providerId={providerId} onReload={reload} />
      )}
    </section>
  )
}
