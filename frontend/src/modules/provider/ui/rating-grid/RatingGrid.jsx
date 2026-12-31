import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { ROUTES } from '../../../../shared/config/routes'
import { buttonClass, ErrorBox, Panel, RatingStars } from '../../../../shared/ui'
import { RatingGroup } from './RatingGroup'

// Presentation only: the "Rating statistics" side panel. The overall average, then the three groups one under the other,
// each with its top 3 feedback options. "See all feedback" shows the rest in every group.
// Customers give the overall stars on their own, so it is not the average of the three groups.
// A guest gets a link to sign in, which brings them back to this page afterwards. `fromState` holds the provider's name and logo.

const TOP_FEEDBACK = 3

const GROUPS = [
  ['service', 'Service'],
  ['friendliness', 'Friendliness'],
  ['room', 'Room'],
]

// The options customers chose, the most chosen first: the groups show these.
const chosenOptions = (group) => group.feedback.filter((option) => option.count > 0).sort((a, b) => b.percent - a.percent)

export function RatingGrid({ ratings, status, errorMessage, onRetry }) {
  const { pathname, search, state } = useLocation()
  const [showAll, setShowAll] = useState(false)

  const groups = status === 'success' ? GROUPS.map(([key, title]) => ({ key, title, ...ratings.subcategories[key] })) : []
  const hasHidden = groups.some((group) => chosenOptions(group).length > TOP_FEEDBACK)

  return (
    <Panel aria-label="Rating statistics" className="md:p-6">
      <h2 className="mt-0 mb-4">Ratings</h2>

      {status === 'guest' && (
        <div className="flex flex-col items-start gap-3">
          <p className="m-0 text-sm text-gray-600">Guests rate the service, the friendliness and the rooms.</p>
          <Link to={ROUTES.login} state={{ from: pathname + search, fromState: state }} className={buttonClass('primary', 'sm')}>Sign in to see ratings</Link>
        </div>
      )}
      {status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading ratings…</p>}
      {status === 'error' && <ErrorBox message={errorMessage} onRetry={onRetry} />}
      {status === 'success' && ratings.totalReviews === 0 && <p className="m-0 text-gray-600">No ratings yet</p>}
      {status === 'success' && ratings.totalReviews > 0 && (
        <>
          {/* items-start: stretched to the panel, the gold part would cover more stars than it should. */}
          <div className="mb-5 flex flex-col items-start gap-1.5 border-b border-slate-200 pb-5">
            <span className="text-xs font-semibold tracking-[0.16em] text-gray-600 uppercase">Overall</span>
            <strong className="font-heading text-3xl">{`${ratings.overall.average.toFixed(1)} / 5`}</strong>
            <RatingStars value={ratings.overall.average} size={20} />
          </div>
          <div className="flex flex-col gap-3">
            {groups.map((group) => (
              <RatingGroup key={group.key} title={group.title} average={group.average} options={chosenOptions(group)} limit={showAll ? null : TOP_FEEDBACK} />
            ))}
          </div>
          {hasHidden && (
            <button
              type="button"
              aria-expanded={showAll}
              onClick={() => setShowAll((open) => !open)}
              className="mt-5 cursor-pointer border-0 bg-transparent p-0 text-sm font-semibold text-primary underline-offset-4 hover:underline"
            >
              {showAll ? 'Show less feedback' : 'See all feedback'}
            </button>
          )}
        </>
      )}
    </Panel>
  )
}
