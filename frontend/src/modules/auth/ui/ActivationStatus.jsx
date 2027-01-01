import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { Button, buttonClass } from '../../../shared/ui'
import { useActivate } from '../hooks/useActivate'
import { useSecondsLeft } from '../hooks/useSecondsLeft'
import { AuthShell } from './AuthShell'
import { LockoutBanner } from './LockoutBanner'
import { ResendActivation } from './ResendActivation'

// UI layer (FE-L02), wireframe §01 frame 2: the page behind the emailed link (CP-REG-S03).

const MESSAGES = {
  active: 'Your account is active. Sign in now.',
  invalid: 'This activation link is invalid, expired, or already used. If you have already activated your account, sign in.',
  unknown: "We couldn't confirm the activation. It may have worked: try signing in.",
}

export function ActivationStatus() {
  const { status, activate, wait } = useActivate()
  const secondsLeft = useSecondsLeft(wait ?? undefined)
  const isWorking = status === 'working'
  return (
    <AuthShell eyebrow="Almost there" title="Activate your account">
      <div className="flex flex-col items-start gap-4">
        {status === 'ready' || isWorking ? (
          <>
            {wait && <LockoutBanner message="Too many attempts." secondsLeft={wait.until === null ? null : secondsLeft} />}
            <Button onClick={activate} disabled={isWorking || secondsLeft > 0}>{isWorking ? 'Activating…' : 'Activate account'}</Button>
          </>
        ) : (
          <>
            <p role={status === 'active' ? 'status' : 'alert'} className="m-0">{MESSAGES[status]}</p>
            <Link to={ROUTES.login} className={buttonClass()}>Sign in</Link>
            {status === 'invalid' && <ResendActivation />}
          </>
        )}
      </div>
    </AuthShell>
  )
}
