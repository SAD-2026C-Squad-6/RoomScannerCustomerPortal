import { useEffect } from 'react'
import { Button } from '../../../../shared/ui'
import { useDeleteReview } from '../../hooks/useDeleteReview'

// The "Delete this review?" window (wireframe §08). It closes with Cancel, the Escape key or a click outside, but not
// while the backend is deleting. Cancel has the focus, so pressing Enter by accident deletes nothing.
//   onDeleted(reviewId)   the review is gone   onClose()   the customer keeps it
export function DeleteReviewDialog({ review, onDeleted, onClose }) {
  const { deleteReview, isDeleting, errorMessage } = useDeleteReview({ onDeleted })

  useEffect(() => {
    const onKey = (event) => event.key === 'Escape' && !isDeleting && onClose()
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [isDeleting, onClose])

  return (
    <div
      className="fixed inset-0 z-10 flex items-center justify-center bg-black/40 p-4"
      onClick={() => !isDeleting && onClose()}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="delete-review-title"
        aria-describedby="delete-review-text"
        className="flex w-full max-w-md flex-col gap-3 rounded-lg border border-slate-300 bg-white p-6 shadow-xl"
        onClick={(event) => event.stopPropagation()}
      >
        <h2 id="delete-review-title" className="m-0">Delete this review?</h2>
        <div id="delete-review-text">
          {review.stay && <p className="m-0 font-semibold">{review.stay.providerName}</p>}
          <p className="m-0">It will be archived and removed from public lists.</p>
        </div>
        {errorMessage && <p role="alert" className="m-0 text-danger">{errorMessage}</p>}
        <div className="flex justify-end gap-2 pt-2">
          <Button variant="secondary" onClick={onClose} disabled={isDeleting} autoFocus>Cancel</Button>
          <Button variant="danger" onClick={() => deleteReview(review.reviewId)} disabled={isDeleting}>
            {isDeleting ? 'Deleting…' : 'Delete'}
          </Button>
        </div>
      </div>
    </div>
  )
}
