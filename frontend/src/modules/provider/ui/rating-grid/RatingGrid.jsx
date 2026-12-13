import { ErrorBox } from '../../../../shared/ui'
import { RatingGroup } from './RatingGroup'

// Presentation only: the "Rating statistics" box. The overall average, then the three groups side by side.
// Customers give the overall stars on their own, so it is not the average of the three groups.

export function RatingGrid({ ratings, status, errorMessage, onRetry }) {
  return (
    <section aria-label="Rating statistics" className="rounded-lg border border-slate-300 bg-white p-5">
      <h2 className="mt-0 mb-3">Rating statistics</h2>

      {status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading ratings…</p>}
      {status === 'error' && <ErrorBox message={errorMessage} onRetry={onRetry} />}
      {status === 'success' && ratings.totalReviews === 0 && <p className="m-0 text-gray-600">No ratings yet</p>}
      {status === 'success' && ratings.totalReviews > 0 && (
        <>
          <p className="mt-0 mb-4">
            {'Overall '}
            <strong>{`${ratings.overall.average.toFixed(1)} / 5`}</strong>
          </p>
          <div className="grid gap-4 md:grid-cols-3">
            <RatingGroup title="Service" group={ratings.subcategories.service} />
            <RatingGroup title="Friendliness" group={ratings.subcategories.friendliness} />
            <RatingGroup title="Room" group={ratings.subcategories.room} />
          </div>
        </>
      )}
    </section>
  )
}
