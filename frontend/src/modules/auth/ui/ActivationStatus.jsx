import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { Button } from '../../../shared/ui'
import { useActivate } from '../hooks/useActivate'

// UI layer (FE-L02), wireframe §01 frame 2: the page behind the emailed link (CP-REG-S03).

const MESSAGES = {
  active: 'Your account is active. Sign in now.',
  invalid: 'This activation link is invalid, expired, or already used. If you have already activated your account, sign in.',
  unknown: "We couldn't confirm the activation. It may have worked: try signing in.",
}

export function ActivationStatus() {
  const { status, activate } = useActivate()
  const isWorking = status === 'working'
  return (
    <section className="mx-auto flex max-w-sm flex-col items-start gap-4">
      <h1 className="m-0">Activate your account</h1>
      {status === 'ready' || isWorking ? (
        <Button onClick={activate} disabled={isWorking}>{isWorking ? 'Activating…' : 'Activate account'}</Button>
      ) : (
        <>
          <p role={status === 'active' ? 'status' : 'alert'} className="m-0">{MESSAGES[status]}</p>
          <Link to={ROUTES.login} className="font-semibold text-primary">Sign in</Link>
        </>
      )}
    </section>
  )
}
