import { useState } from 'react'
import { Button } from '../../../../shared/ui'
import { AllReviews } from './AllReviews'
import { ReviewCard } from './ReviewCard'

// The "Reviews" box: the newest 4. "See all reviews" opens the window with the rest, only when there are more.

const SHOWN_ON_PAGE = 4

export function ReviewList({ reviews, totalReviews, hasMore, isLoadingMore, moreErrorMessage, reviewsChanged, onLoadMore }) {
  const [allOpen, setAllOpen] = useState(false)

  return (
    <section aria-label="Reviews" className="rounded-lg border border-slate-300 bg-white p-5">
      <div className="mb-3 flex items-center justify-between gap-3">
        <h2 className="m-0">Reviews</h2>
        {reviews.length > SHOWN_ON_PAGE && (
          <Button variant="secondary" size="sm" onClick={() => setAllOpen(true)}>See all reviews</Button>
        )}
      </div>

      {reviews.length === 0 ? (
        <p className="m-0 text-gray-600">No reviews yet</p>
      ) : (
        <ul className="m-0 flex list-none flex-col gap-2 p-0">
          {reviews.slice(0, SHOWN_ON_PAGE).map((review) => (
            <ReviewCard key={review.reviewId} review={review} />
          ))}
        </ul>
      )}

      {allOpen && (
        <AllReviews
          reviews={reviews}
          totalReviews={totalReviews}
          hasMore={hasMore}
          isLoadingMore={isLoadingMore}
          errorMessage={moreErrorMessage}
          reviewsChanged={reviewsChanged}
          onLoadMore={onLoadMore}
          onClose={() => setAllOpen(false)}
        />
      )}
    </section>
  )
}
