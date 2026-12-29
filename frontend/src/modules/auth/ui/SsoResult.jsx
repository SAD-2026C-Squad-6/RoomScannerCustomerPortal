import { useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { useProfileStore } from '../../../shared/state/profileStore'
import { Button } from '../../../shared/ui'
import { useSsoResult } from '../hooks/useSsoResult'
import { EMPTY_PERSONAL } from '../utils/accountRules'
import { AuthShell } from './AuthShell'
import { FormBanner } from './FormBanner'
import { SessionRetry } from './SessionRetry'
import { GoogleButton } from './GoogleButton'
import { PersonalFields } from './PersonalFields'

// UI layer (FE-L02), wireframe §01 frames 3 and 4: the page Google sign-in comes back to.

export function SsoResult() {
  const { view, result, errors, isSubmitting, register, switchAccount, retry, secondsLeft } = useSsoResult()
  const email = useProfileStore((state) => state.email)
  const [form, setForm] = useState(EMPTY_PERSONAL)

  if (view === 'done') return <Navigate to={ROUTES.home} replace />

  return (
    <AuthShell eyebrow="Google account" title="Continue with Google">
      {view === 'working' && <p role="status" className="m-0 text-sm">Signing you in…</p>}
      {view === 'result' && (
        <>
          <FormBanner>{result.message}</FormBanner>
          {result.action === 'open' && (
            <Link reloadDocument to={ROUTES.home} className="font-semibold text-primary underline decoration-gold/70 underline-offset-4 hover:decoration-primary">Open RoomScanner</Link>
          )}
          {result.action === 'google' && <GoogleButton />}
          {result.action === 'retry' && (
            <Button onClick={retry} disabled={secondsLeft > 0}>
              {secondsLeft > 0 ? `Try again in ${secondsLeft}s` : 'Try again'}
            </Button>
          )}
          {result.action !== 'google' && <Link to={ROUTES.login} className="font-semibold text-primary underline decoration-gold/70 underline-offset-4 hover:decoration-primary">Sign in</Link>}
        </>
      )}
      {view === 'restoreFailed' && <SessionRetry />}
      {view === 'switch' && (
        <>
          <p className="m-0">{`You are signed in${email ? ` as ${email}` : ''}. Sign out and continue with Google?`}</p>
          <div className="flex flex-wrap items-center gap-4">
            <Button onClick={switchAccount}>Sign out and continue</Button>
            <Link to={ROUTES.home} className="font-semibold text-primary underline decoration-gold/70 underline-offset-4 hover:decoration-primary">Cancel</Link>
          </div>
        </>
      )}
      {view === 'register' && (
        <form
          noValidate
          className="flex flex-col gap-4"
          onSubmit={(event) => {
            event.preventDefault()
            register(form)
          }}
        >
          <p className="m-0">A few more details to create your account.</p>
          <PersonalFields form={form} errors={errors} onChange={(fields) => setForm((current) => ({ ...current, ...fields }))} />
          <Button type="submit" disabled={isSubmitting}>{isSubmitting ? 'Creating account…' : 'Create account'}</Button>
        </form>
      )}
    </AuthShell>
  )
}
