import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { Button, FormField } from '../../../shared/ui'
import { useRegister } from '../hooks/useRegister'
import { useSecondsLeft } from '../hooks/useSecondsLeft'
import { EMPTY_PERSONAL, PASSWORD_HINT } from '../utils/accountRules'
import { CheckEmailPanel } from './CheckEmailPanel'
import { FormBanner } from './FormBanner'
import { GoogleButton } from './GoogleButton'
import { AuthShell, OrDivider } from './AuthShell'
import { LockoutBanner } from './LockoutBanner'
import { PersonalFields } from './PersonalFields'

// UI layer (FE-L02), wireframe §01 frame 1. After success it shows "Check your email".

const EMPTY_FORM = { email: '', ...EMPTY_PERSONAL, passportNumber: '', password: '', repeatPassword: '' }
const signInLink = <Link to={ROUTES.login} className="font-semibold text-primary underline decoration-gold/70 underline-offset-4 hover:decoration-primary">Sign in</Link>

export function RegisterForm() {
  const { register, isSubmitting, errors, isEmailTaken, errorMessage, wait, sentTo } = useRegister()
  const secondsLeft = useSecondsLeft(wait ?? undefined)
  const [form, setForm] = useState(EMPTY_FORM)
  const change = (fields) => setForm((current) => ({ ...current, ...fields }))

  if (sentTo) return <CheckEmailPanel email={sentTo} />

  const handleSubmit = (event) => {
    event.preventDefault()
    register({ ...form, email: form.email.trim() })
  }
  const input = (name, type, autoComplete) => (field) => (
    <input {...field} type={type} autoComplete={autoComplete} value={form[name]} onChange={(e) => change({ [name]: e.target.value })} />
  )

  return (
    <AuthShell eyebrow="Join RoomScanner" title="Create an account">
      {/* noValidate: our own messages show under the fields instead of the browser's. */}
      <form onSubmit={handleSubmit} noValidate className="flex flex-col gap-4">
        {errorMessage && <FormBanner>{errorMessage}</FormBanner>}
        {wait && <LockoutBanner message="Too many attempts." secondsLeft={wait.until === null ? null : secondsLeft} />}
        <FormField label="Email" error={errors.email}>{input('email', 'email', 'email')}</FormField>
        {isEmailTaken && <p className="m-0 text-sm">{signInLink} with this email instead.</p>}
        <PersonalFields form={form} errors={errors} onChange={change} />
        <FormField label="Password" hint={PASSWORD_HINT} error={errors.password}>{input('password', 'password', 'new-password')}</FormField>
        <FormField label="Repeat password" error={errors.repeatPassword}>{input('repeatPassword', 'password', 'new-password')}</FormField>
        <FormField label="Passport number (optional)" error={errors.passportNumber}>{input('passportNumber', 'text', 'off')}</FormField>
        <Button type="submit" disabled={isSubmitting || secondsLeft > 0}>{isSubmitting ? 'Creating account…' : 'Create account'}</Button>
        <OrDivider />
        <GoogleButton />
        <p className="m-0 text-sm">Already have an account? {signInLink}</p>
      </form>
    </AuthShell>
  )
}
