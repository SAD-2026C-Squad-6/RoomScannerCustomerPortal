import { useState } from 'react'
import { authService } from '../services/authService'
import { waitFor } from './useSecondsLeft'

// Hook layer (FE-L03): "Send the activation email again" (POST /auth/activation/resend, CP-REG-S03).
// The backend always answers 202, also for an email without a pending account, so the page never says who has one.
// It sends at most one email a minute per account: after a 202 the button waits a minute, so a second press can't
// look like it worked while nothing was sent.
//   notBefore   seconds to wait before the first press (60 right after registering: the minute counts from there)

const ONE_MINUTE = 60
const MESSAGES = {
  AUTH_DEPENDENCY_UNAVAILABLE: "We can't send emails right now. Your last link still works. Try again later.",
}

export function useResendActivation({ notBefore = 0 } = {}) {
  const [status, setStatus] = useState('idle') // idle | sending | sent
  const [errorMessage, setErrorMessage] = useState(null)
  const [emailError, setEmailError] = useState(null)
  const [wait, setWait] = useState(() => (notBefore > 0 ? waitFor(notBefore) : null))

  const send = async (email) => {
    setStatus('sending')
    setErrorMessage(null)
    setEmailError(null)
    try {
      await authService.resendActivation(email.trim())
      setStatus('sent')
      setWait(waitFor(ONE_MINUTE))
    } catch (error) {
      setStatus('idle')
      if (error.code === 'AUTH_RATE_LIMITED') {
        setErrorMessage('Too many attempts.')
        setWait(waitFor(error.retryAfterSeconds ?? ONE_MINUTE))
      } else if (error.code === 'VALIDATION_FAILED') {
        setEmailError('Enter the email you registered with.')
      } else {
        setErrorMessage(MESSAGES[error.code] ?? "Can't reach RoomScanner. Try again.")
      }
    }
  }

  return { send, status, errorMessage, emailError, wait }
}
