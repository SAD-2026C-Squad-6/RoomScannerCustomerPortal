import { useState } from 'react'
import { reviewService } from '../services/reviewService'

// Hook layer (FE-L03): deletes one review. The page takes it off the list when the backend has answered.
//   onDeleted(reviewId)   deleted now, or already gone (404), e.g. deleted in another tab
// Any other failure stays here as `errorMessage`, and the review stays.
export function useDeleteReview({ onDeleted }) {
  const [isDeleting, setIsDeleting] = useState(false)
  const [errorMessage, setErrorMessage] = useState(null)

  const deleteReview = async (reviewId) => {
    setIsDeleting(true)
    setErrorMessage(null)
    try {
      await reviewService.deleteReview(reviewId)
      onDeleted(reviewId)
    } catch (error) {
      if (error.code === 'REVIEW_NOT_FOUND') onDeleted(reviewId)
      else setErrorMessage(error.message)
    } finally {
      setIsDeleting(false)
    }
  }

  return { deleteReview, isDeleting, errorMessage }
}
