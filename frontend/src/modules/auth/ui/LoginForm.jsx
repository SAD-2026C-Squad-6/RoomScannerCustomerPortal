import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { Button } from '../../../shared/ui'
import { useLogin } from '../hooks/useLogin'

// UI layer (FE-L02): renders and handles input only. Data and behaviour come from useLogin.
// The full page (phone login, Google button, validation) is built in card #44.

const FIELD = 'flex flex-col gap-1'
const INPUT = 'rounded-md border border-slate-300 p-2'

export function LoginForm() {
  const { login, isSubmitting, errorMessage } = useLogin()
  const navigate = useNavigate()
  const location = useLocation()
  const [identifier, setIdentifier] = useState('')
  const [password, setPassword] = useState('')

  const handleSubmit = async (event) => {
    event.preventDefault()
    const ok = await login({ identifier, password })
    if (ok) navigate(location.state?.from ?? ROUTES.home, { replace: true })
  }

  return (
    <section className="max-w-sm">
      <h1>Sign in</h1>
      <form onSubmit={handleSubmit} className="flex flex-col gap-3">
        <label className={FIELD}>
          Email or phone
          <input className={INPUT} value={identifier} onChange={(e) => setIdentifier(e.target.value)} autoComplete="username" required />
        </label>
        <label className={FIELD}>
          Password
          <input
            className={INPUT}
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            autoComplete="current-password"
            required
          />
        </label>
        {errorMessage && (
          <p role="alert" className="m-0 text-danger">
            {errorMessage}
          </p>
        )}
        <Button type="submit" disabled={isSubmitting}>
          {isSubmitting ? 'Signing in…' : 'Sign in'}
        </Button>
      </form>
    </section>
  )
}
