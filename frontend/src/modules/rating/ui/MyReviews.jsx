import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ROUTES, toEditReview } from '../../../shared/config/routes'
import { byHand } from '../../../shared/http/session'
import { Button, ErrorBox, PageHeader } from '../../../shared/ui'
import { useMyReviews } from '../hooks/useMyReviews'
import { DeleteReviewDialog } from './my-reviews/DeleteReviewDialog'
import { ReviewCard } from './my-reviews/ReviewCard'

// "My reviews" (wireframe §08): the customer's own reviews, newest first, and the window to delete one.
// This component calls the hook and puts the parts together.

export function MyReviews() {
  const navigate = useNavigate()
  const list = useMyReviews()
  const [toDelete, setToDelete] = useState(null) // the review in the "Delete this review?" window

  const closeDialog = () => setToDelete(null)
  const handleDeleted = (reviewId) => {
    closeDialog()
    list.removeFromList(reviewId)
  }

  return (
    <section aria-label="My reviews" className="mx-auto flex max-w-4xl flex-col gap-5">
      <PageHeader eyebrow="Account" title="My reviews" description="What you wrote about your stays. You can edit or delete it." />

      {list.status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading your reviews…</p>}
      {list.status === 'error' && <ErrorBox message={list.errorMessage} onRetry={list.reload} />}
      {list.status === 'success' && (
        <>
          {list.reviews.length === 0 && !list.hasMore && (
            <div className="rounded-2xl border border-dashed border-slate-300 p-6 text-center">
              <p className="m-0 font-semibold">You have no reviews yet</p>
              <p className="m-0 mt-1 text-gray-600">
                Stays you can review appear in Not Reviewed under{' '}
                <Link to={ROUTES.myBookings} className="font-semibold text-primary">My bookings</Link>.
              </p>
            </div>
          )}
          <ul className="m-0 flex list-none flex-col gap-4 p-0">
            {list.reviews.map((review) => (
              <li key={review.reviewId}>
                <ReviewCard
                  review={review}
                  onEdit={() => navigate(toEditReview(review.reviewId))}
                  onDelete={() => setToDelete(review)}
                />
              </li>
            ))}
          </ul>
          {list.errorMessage && <p role="alert" className="m-0 text-center text-danger">{list.errorMessage}</p>}
          {list.hasMore && (
            <Button variant="secondary" className="self-center" onClick={byHand(list.loadMore)} disabled={list.isLoadingMore}>
              {list.isLoadingMore ? 'Loading more reviews…' : 'Load more'}
            </Button>
          )}
        </>
      )}

      {toDelete && <DeleteReviewDialog review={toDelete} onDeleted={handleDeleted} onClose={closeDialog} />}
    </section>
  )
}
