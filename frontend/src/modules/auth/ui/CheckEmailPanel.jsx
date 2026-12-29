import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { AuthShell } from './AuthShell'
import { ResendActivation } from './ResendActivation'

// Shown after the account was created (wireframe §01 frame 5). "Send again" opens after a minute: the backend sends one
// email a minute per account, counted from the registration (contract: POST /auth/activation/resend).
export function CheckEmailPanel({ email }) {
  return (
    <AuthShell eyebrow="One more step" title="Check your email">
      <p role="status" className="m-0">We sent an activation link to <strong>{email}</strong>. It works for 24 hours.</p>
      <p className="m-0 text-sm text-gray-600">No email? Check your spam folder, or ask for a new link.</p>
      <ResendActivation email={email} fixedEmail notBefore={60} />
      <Link to={ROUTES.login} className="font-semibold text-primary underline decoration-gold/70 underline-offset-4 hover:decoration-primary">Back to sign in</Link>
    </AuthShell>
  )
}
