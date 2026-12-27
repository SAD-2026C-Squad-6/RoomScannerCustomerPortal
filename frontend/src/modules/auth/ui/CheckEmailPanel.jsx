import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { AuthShell } from './AuthShell'

// Shown after the account was created (wireframe §01 frame 5).
export function CheckEmailPanel({ email }) {
  return (
    <AuthShell eyebrow="One more step" title="Check your email">
      <p role="status" className="m-0">We sent an activation link to <strong>{email}</strong>. It works for 24 hours.</p>
      <Link to={ROUTES.login} className="font-semibold text-primary">Back to sign in</Link>
    </AuthShell>
  )
}
