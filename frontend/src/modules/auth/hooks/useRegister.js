import { useState } from 'react'
import { authService } from '../services/authService'
import { formErrors, PHONE_TAKEN, serverErrors } from '../utils/accountRules'
import { startResendWait } from './useResendActivation'
import { waitFor } from './useSecondsLeft'

// Hook layer (FE-L03): checks the form, creates the account and maps the errors to the fields (#44 §3).

const FIELDS = ['email', 'phone', 'countryOfResidence', 'birthday', 'password', 'repeatPassword']

export function useRegister() {
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [errors, setErrors] = useState({}) // { [field]: message }
  const [isEmailTaken, setIsEmailTaken] = useState(false) // adds a "Sign in" link under Email
  const [errorMessage, setErrorMessage] = useState(null)
  const [wait, setWait] = useState(null) // { from, until } after 429: nothing was created, the form is kept
  const [sentTo, setSentTo] = useState(null) // the email the activation link was sent to

  const register = async (form) => {
    setErrorMessage(null)
    setIsEmailTaken(false)
    setWait(null)
    const problems = formErrors(form, FIELDS)
    setErrors(problems)
    if (Object.keys(problems).length) return

    setIsSubmitting(true)
    try {
      await authService.register({ ...form, passportNumber: form.passportNumber.trim() || null })
      // The backend counts the first minute for a new link from here, wherever the customer goes next.
      startResendWait(form.email)
      setSentTo(form.email)
    } catch (error) {
      if (error.code === 'VALIDATION_FAILED') setErrors(serverErrors(error.details))
      else if (error.code === 'DUPLICATE_EMAIL') {
        setErrors({ email: 'This email is already registered.' })
        setIsEmailTaken(true)
      } else if (error.code === 'DUPLICATE_PHONE') setErrors({ phone: PHONE_TAKEN })
      else if (error.status === 429 && error.code === 'AUTH_RATE_LIMITED') setWait(waitFor(error.retryAfterSeconds))
      else setErrorMessage("Can't create your account right now. Try again.")
    } finally {
      setIsSubmitting(false)
    }
  }

  return { register, isSubmitting, errors, isEmailTaken, errorMessage, wait, sentTo }
}
