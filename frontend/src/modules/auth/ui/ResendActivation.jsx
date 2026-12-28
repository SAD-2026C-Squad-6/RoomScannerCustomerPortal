import { useState } from 'react'
import { Button, FormField } from '../../../shared/ui'
import { useResendActivation } from '../hooks/useResendActivation'
import { useSecondsLeft } from '../hooks/useSecondsLeft'

// UI layer (FE-L02): "Send the activation email again". Used by the sign-in page (403 ACCOUNT_NOT_ACTIVATED), the
// page of an expired activation link, and the "Check your email" panel. It is its own <form>: put it next to another
// form, never inside one.
//   email       the email to start with ('' when unknown)
//   fixedEmail  true when the email is known for sure (right after registering): no field, only the button
//   notBefore   seconds before the first press (60 after registering, contract: the first minute counts from there)

export function ResendActivation({ email: initialEmail = '', fixedEmail = false, notBefore = 0 }) {
  const [email, setEmail] = useState(initialEmail)
  const { send, status, errorMessage, emailError, wait } = useResendActivation({ email, notBefore })
  const secondsLeft = useSecondsLeft(wait ?? undefined)
  const isSending = status === 'sending'

  const handleSubmit = (event) => {
    event.preventDefault()
    send(email)
  }

  let label = 'Send the activation email again'
  if (isSending) label = 'Sending…'
  else if (secondsLeft > 0) label = `Send again in ${secondsLeft}s`

  return (
    <form aria-label="Activation email" onSubmit={handleSubmit} className="flex flex-col gap-3">
      {!fixedEmail && (
        <FormField label="Email for the activation link" error={emailError ?? undefined}>
          {(field) => (
            <input {...field} type="email" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" required />
          )}
        </FormField>
      )}
      <Button type="submit" variant="secondary" size="sm" className="self-start" disabled={isSending || secondsLeft > 0}>
        {label}
      </Button>
      {status === 'sent' && (
        <p role="status" className="m-0 text-sm">
          If this email has an account waiting for activation, a new link is on its way. It works for 24 hours, and the
          older links stop working.
        </p>
      )}
      {errorMessage && <p role="alert" className="m-0 text-sm text-danger">{errorMessage}</p>}
    </form>
  )
}
