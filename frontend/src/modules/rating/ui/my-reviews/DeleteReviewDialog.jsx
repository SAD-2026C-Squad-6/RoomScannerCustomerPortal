import { DialogUI } from '../../../../headless'
import { Button } from '../../../../shared/ui'
import { useDeleteReview } from '../../hooks/useDeleteReview'

// The "Delete this review?" window (wireframe §08). It closes with Cancel, the Escape key or a click outside, but not
// while the backend is deleting (canClose). Cancel has the focus, so pressing Enter by accident deletes nothing.
// The window itself is the headless DialogUI.
//   onDeleted(reviewId)   the review is gone   onClose()   the customer keeps it
export function DeleteReviewDialog({ review, onDeleted, onClose }) {
  const { deleteReview, isDeleting, errorMessage } = useDeleteReview({ onDeleted })

  return (
    <DialogUI
      labelledBy="delete-review-title"
      describedBy="delete-review-text"
      onClose={onClose}
      canClose={!isDeleting}
      className="max-w-md gap-3"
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
    </DialogUI>
  )
}
