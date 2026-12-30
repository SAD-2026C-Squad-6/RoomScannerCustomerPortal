import { Link } from 'react-router-dom'
import { ROUTES } from '../../../../shared/config/routes'
import { buttonClass, Panel } from '../../../../shared/ui'

// Shown instead of the events when the backend says Premium is required (wireframe §09, last frame).
export function UpgradePrompt() {
  return (
    <Panel aria-label="Premium required" className="mx-auto flex max-w-md flex-col items-center gap-3 text-center">
      <h2 className="m-0">Upgrade to Premium to view events</h2>
      <p className="m-0 text-gray-600">
        Regional events, Favourites and suggested places to stay are part of the Premium plan.
      </p>
      <Link to={ROUTES.premium} className={buttonClass('primary')}>
        Upgrade to Premium
      </Link>
    </Panel>
  )
}
