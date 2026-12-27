import { formatDateRange } from '../../../shared/format/formatDate'
import { ErrorBox, PageHeader, Panel } from '../../../shared/ui'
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
    <section aria-label={title} className="mx-auto flex max-w-3xl flex-col gap-5">
      <PageHeader
        eyebrow={stay?.providerName ?? 'Reviews'}
        title={title}
        description={stay && `Stay dates: ${formatDateRange(stay.checkIn, stay.checkOut)}`}
      />

      {status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading…</p>}
      {status === 'error' && <ErrorBox message={errorMessage} onRetry={reload} />}
      {status === 'notFound' && <SaveProblem problem={reviewId ? NOT_FOUND.edit : NOT_FOUND.write} />}
      {status === 'success' && (
        <Panel>
          <ReviewFields review={review} bookingRef={bookingRef} providerId={providerId} onReload={reload} />
        </Panel>
      )}
    </section>
  )
}
