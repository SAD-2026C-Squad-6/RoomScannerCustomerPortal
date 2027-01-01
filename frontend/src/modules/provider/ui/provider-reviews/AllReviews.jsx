import { useEffect } from 'react'
import { byHand } from '../../../../shared/http/session'
import { Button, ErrorBox } from '../../../../shared/ui'
import { ReviewCard } from './ReviewCard'

// The "All reviews" window: every review loaded so far, newest first. "Load more reviews" adds the next 20.
// When the reviews changed in the meantime, the list starts again from the newest 20 and a message says why.
// It closes with the button, the Escape key or a click outside.

export function AllReviews({ reviews, totalReviews, hasMore, isLoadingMore, errorMessage, reviewsChanged, onLoadMore, onClose }) {
  useEffect(() => {
    const onKey = (event) => event.key === 'Escape' && onClose()
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [onClose])

  return (
    <div className="fixed inset-0 z-10 flex items-center justify-center bg-black/40 p-4" onClick={onClose}>
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="all-reviews-title"
        className="flex max-h-full w-full max-w-2xl flex-col gap-4 rounded-lg border border-slate-300 bg-white p-6 shadow-xl"
        onClick={(event) => event.stopPropagation()}
      >
        <div className="border-b border-slate-200 pb-2">
          <h2 id="all-reviews-title" className="m-0">All reviews</h2>
          <p aria-live="polite" className="m-0 mt-1 text-sm text-gray-600">
            {`Showing ${reviews.length} of ${totalReviews} reviews, newest first`}
          </p>
          {reviewsChanged && (
            <p role="status" className="m-0 mt-2 text-sm font-semibold">The reviews have changed. Showing the newest ones.</p>
          )}
        </div>

        {/* Only the list scrolls: the title and Close stay in view. */}
        <div className="flex min-h-0 flex-col gap-3 overflow-y-auto">
          <ul className="m-0 flex list-none flex-col divide-y divide-slate-200 p-0">
            {reviews.map((review) => (
              <ReviewCard key={review.reviewId} review={review} />
            ))}
          </ul>
          {errorMessage && <ErrorBox message={errorMessage} onRetry={onLoadMore} />}
          {hasMore && !errorMessage && (
            <Button variant="secondary" className="shrink-0" onClick={byHand(onLoadMore)} disabled={isLoadingMore}>
              {isLoadingMore ? 'Loading more reviews…' : 'Load more reviews'}
            </Button>
          )}
        </div>

        <div className="flex justify-end border-t border-slate-200 pt-4">
          <Button onClick={onClose} autoFocus>Close</Button>
        </div>
      </div>
    </div>
  )
}
