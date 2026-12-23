import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'

// Shown after the account was created (wireframe §01 frame 5).
export function CheckEmailPanel({ email }) {
  return (
    <section className="mx-auto max-w-sm">
      <h1>Check your email</h1>
      <p role="status">We sent an activation link to <strong>{email}</strong>. It works for 24 hours.</p>
      <Link to={ROUTES.login} className="font-semibold text-primary">Back to sign in</Link>
    </section>
  )
}
