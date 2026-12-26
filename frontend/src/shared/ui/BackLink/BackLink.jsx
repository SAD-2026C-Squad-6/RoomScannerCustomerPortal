import { Link } from 'react-router-dom'

// Common UI (FE-M01): "← Back to …" in the header of task pages.
export function BackLink({ to, label }) {
  return <Link to={to} className="rs-nav-link text-primary">{`← ${label}`}</Link>
}
