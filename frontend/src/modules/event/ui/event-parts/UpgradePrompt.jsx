import { Link } from 'react-router-dom'
import { ROUTES } from '../../../../shared/config/routes'

// Shown instead of the events when the backend says Premium is required (wireframe §09, last frame).
export function UpgradePrompt() {
  return (
    <section
      aria-label="Premium required"
      className="mx-auto flex max-w-md flex-col items-center gap-3 rounded-lg border border-slate-300 bg-white p-6 text-center"
    >
      <h2 className="m-0">Upgrade to Premium to view events</h2>
      <p className="m-0 text-gray-600">
        Regional events, favorites and suggested places to stay are part of the Premium plan.
      </p>
      <Link to={ROUTES.premium} className="rounded-md bg-primary px-5 py-2.5 font-semibold text-white">
        Upgrade to Premium
      </Link>
    </section>
  )
}
