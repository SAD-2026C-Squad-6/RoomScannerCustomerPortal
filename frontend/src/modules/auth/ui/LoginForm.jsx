import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { Button, CallingCodeSelect, FormField } from '../../../shared/ui'
import { isPhoneNumber, useLogin } from '../hooks/useLogin'
import { useSecondsLeft } from '../hooks/useSecondsLeft'
import { FormBanner } from './FormBanner'
import { GoogleButton } from './GoogleButton'
import { AuthShell, OrDivider } from './AuthShell'
import { LockoutBanner } from './LockoutBanner'
import { ResendActivation } from './ResendActivation'

// UI layer (FE-L02), wireframe §02: renders and handles input only. Data and behaviour come from useLogin.

export function LoginForm() {
  const { login, isSubmitting, errorMessage, callingCodeError, lockout, activationEmail } = useLogin()
  const secondsLeft = useSecondsLeft(lockout ?? undefined)
  const navigate = useNavigate()
  // The page that sent the customer here, and the router state it had (for example a hotel's name). Both can be missing.
  const { from = ROUTES.home, fromState } = useLocation().state ?? {}
  const [identifier, setIdentifier] = useState('')
  const [callingCode, setCallingCode] = useState('')
  const [password, setPassword] = useState('')

  const handleSubmit = async (event) => {
    event.preventDefault()
    const session = await login({ identifier, callingCode: callingCode || null, password })
    if (!session) return
    // An admin with no page to go back to opens the admin page; the home page is made for customers (#134, #147).
    if (session.role === 'ADMIN' && from === ROUTES.home) navigate(ROUTES.admin, { replace: true })
    else navigate(from, { replace: true, state: fromState })
  }

  return (
    <AuthShell eyebrow="Welcome back" title="Sign in">
      <form onSubmit={handleSubmit} className="flex flex-col gap-4">
        {errorMessage && <FormBanner>{errorMessage}</FormBanner>}
        {lockout && <LockoutBanner message={lockout.message} secondsLeft={lockout.until === null ? null : secondsLeft} />}
        <FormField label="Email or phone number" hint="Phone login needs country code.">
          {(field) => <input {...field} value={identifier} onChange={(e) => setIdentifier(e.target.value)} autoComplete="username" required />}
        </FormField>
        {isPhoneNumber(identifier) && (
          <FormField label="Country calling code" error={callingCodeError ?? undefined}>
            {(field) => <CallingCodeSelect {...field} value={callingCode} onChange={setCallingCode} placeholder="Choose a code" />}
          </FormField>
        )}
        <FormField label="Password">
          {(field) => <input {...field} type="password" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="current-password" required />}
        </FormField>
        <Button type="submit" disabled={isSubmitting || secondsLeft > 0}>{isSubmitting ? 'Signing in…' : 'Sign in'}</Button>
        <OrDivider />
        <GoogleButton />
        <p className="m-0 text-sm">
          New to RoomScanner? <Link to={ROUTES.register} className="font-semibold text-primary underline decoration-gold/70 underline-offset-4 hover:decoration-primary">Create account</Link>
        </p>
      </form>
      {activationEmail !== null && (
        // Its own form, under the sign-in form. A phone number can't receive the link: then the customer types the email.
        // A new form only for another refused address; the waits are kept outside it (useResendWaits).
        <ResendActivation key={activationEmail} email={activationEmail} />
      )}
    </AuthShell>
  )
}
