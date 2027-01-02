import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { HeadlessTableUI } from '../../../headless'
import { ROUTES, toEditReview } from '../../../shared/config/routes'
import { byHand } from '../../../shared/http/session'
import { ErrorBox, PageHeader } from '../../../shared/ui'
import { useMyReviews } from '../hooks/useMyReviews'
import { DeleteReviewDialog } from './my-reviews/DeleteReviewDialog'
import { ReviewCard } from './my-reviews/ReviewCard'

// "My reviews" (wireframe §08): the customer's own reviews, newest first, and the window to delete one.
// This component calls the hook and puts the parts together. The list itself is the headless table (FE-U01): a page
// can pass its own RowTemplate and layout to show the same reviews, Edit, Delete and Load more with another look.

// The default template: how ONE review looks. item = the review · actions = { onEdit, onDelete }
// ReviewCard calls onEdit() and onDelete() with no argument, so the template adds the review it is showing.
export function ReviewRow({ item, actions }) {
  return <ReviewCard review={item} onEdit={() => actions.onEdit(item)} onDelete={() => actions.onDelete(item)} />
}

export function MyReviews({ RowTemplate = ReviewRow, layout = 'list' }) {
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
        <HeadlessTableUI
          label="Your reviews"
          data={list.reviews}
          getKey={(review) => review.reviewId}
          RowTemplate={RowTemplate}
          rowActions={{ onEdit: (review) => navigate(toEditReview(review.reviewId)), onDelete: setToDelete }}
          layout={layout}
          emptyText={
            <>
              <p className="m-0 font-semibold text-gray-900">You have no reviews yet</p>
              <p className="m-0 mt-1 text-gray-600">
                Stays you can review appear in Not Reviewed under{' '}
                <Link to={ROUTES.myBookings} className="font-semibold text-primary">My bookings</Link>.
              </p>
            </>
          }
          loadMore={{
            hasMore: list.hasMore,
            isLoading: list.isLoadingMore,
            onLoadMore: byHand(list.loadMore), // a click by the customer, so a refused request may be tried again
            loadingText: 'Loading more reviews…',
            errorMessage: list.errorMessage,
          }}
        />
      )}

      {toDelete && <DeleteReviewDialog review={toDelete} onDeleted={handleDeleted} onClose={closeDialog} />}
    </section>
  )
}
