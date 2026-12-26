import { Link, useLocation } from 'react-router-dom'
import { ROUTES } from '../../../../shared/config/routes'
import { ErrorBox, RatingStars } from '../../../../shared/ui'
import { RatingGroup } from './RatingGroup'

// Presentation only: the "Rating statistics" box. The overall average, then the three groups side by side.
// Customers give the overall stars on their own, so it is not the average of the three groups.
// A guest gets a link to sign in, which brings them back to this page afterwards.

export function RatingGrid({ ratings, status, errorMessage, onRetry }) {
  const { pathname, search } = useLocation()

  return (
    <section aria-label="Rating statistics" className="rounded-lg border border-slate-300 bg-white p-5">
      <h2 className="mt-0 mb-3">Rating statistics</h2>

      {status === 'guest' && (
        <Link to={ROUTES.login} state={{ from: pathname + search }} className="font-semibold text-primary">Sign in to see ratings</Link>
      )}
      {status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading ratings…</p>}
      {status === 'error' && <ErrorBox message={errorMessage} onRetry={onRetry} />}
      {status === 'success' && ratings.totalReviews === 0 && <p className="m-0 text-gray-600">No ratings yet</p>}
      {status === 'success' && ratings.totalReviews > 0 && (
        <>
          <div className="mb-5 flex flex-wrap items-center gap-x-4 gap-y-1">
            <span className="text-xs font-semibold tracking-[0.16em] text-gray-600 uppercase">Overall</span>
            <RatingStars value={ratings.overall.average} size={24} />
            <strong className="font-heading text-2xl">{`${ratings.overall.average.toFixed(1)} / 5`}</strong>
          </div>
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
