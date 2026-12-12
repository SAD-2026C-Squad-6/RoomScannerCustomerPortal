import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { Button } from '../../../shared/ui'
import { useLogin } from '../hooks/useLogin'
import './LoginForm.css'

// UI layer (FE-L02): renders and handles input only. Data and behaviour come from useLogin.
// The full page (phone login, Google button, validation) is built in card #44.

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
    <section className="login-form">
      <h1>Sign in</h1>
      <form onSubmit={handleSubmit} className="login-form__form">
        <label>
          Email or phone
          <input value={identifier} onChange={(e) => setIdentifier(e.target.value)} autoComplete="username" required />
        </label>
        <label>
          Password
          <input
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            autoComplete="current-password"
            required
          />
        </label>
        {errorMessage && (
          <p role="alert" className="login-form__error">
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
