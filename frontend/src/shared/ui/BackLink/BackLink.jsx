import { Link } from 'react-router-dom'

// Common UI (FE-M01): "← Back to …" in the header of task pages.
export function BackLink({ to, label }) {
  return <Link to={to} className="font-semibold text-primary">{`← ${label}`}</Link>
}
