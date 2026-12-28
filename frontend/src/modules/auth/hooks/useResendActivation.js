import { useState } from 'react'
import { create } from 'zustand'
import { authService } from '../services/authService'
import { waitFor } from './useSecondsLeft'

// Hook layer (FE-L03): "Send the activation email again" (POST /auth/activation/resend, CP-REG-S03).
// The backend always answers 202, also for an email without a pending account, so the page never says who has one.
// It sends at most one email a minute per account: after a 202 the button waits a minute, so a second press can't
// look like it worked while nothing was sent.
//   email       the address in the form now: the wait after a 202 belongs to that address
//   notBefore   seconds to wait before the first press (60 right after registering: the minute counts from there)

const ONE_MINUTE = 60
const MESSAGES = {
  AUTH_DEPENDENCY_UNAVAILABLE: "We can't send emails right now. Your last link still works. Try again later.",
}

// The waits live outside the form, for this tab: the sign-in page takes the form away and puts it back (another
// sign-in, another address), and a wait must not end because of that.
//   limited  after a 429: for this browser, whatever the address (the limit counts per source)
//   sent     after a 202: per address
export const useResendWaits = create(() => ({ limited: null, sent: {} }))
export const resetResendWaits = () => useResendWaits.setState({ limited: null, sent: {} })

const addressKey = (email) => email.trim().toLowerCase()

// The wait that ends last (each one is { from, until } or null).
function longest(...waits) {
  return waits.filter(Boolean).reduce((last, wait) => (!last || wait.until > last.until ? wait : last), null)
}

export function useResendActivation({ email = '', notBefore = 0 } = {}) {
  const [status, setStatus] = useState('idle') // idle | sending | sent
  const [errorMessage, setErrorMessage] = useState(null)
  const [emailError, setEmailError] = useState(null)
  const [firstWait] = useState(() => (notBefore > 0 ? waitFor(notBefore) : null))
  const limited = useResendWaits((state) => state.limited)
  const sent = useResendWaits((state) => state.sent[addressKey(email)])

  const send = async (address) => {
    setStatus('sending')
    setErrorMessage(null)
    setEmailError(null)
    try {
      await authService.resendActivation(address.trim())
      setStatus('sent')
      useResendWaits.setState((state) => ({ sent: { ...state.sent, [addressKey(address)]: waitFor(ONE_MINUTE) } }))
    } catch (error) {
      setStatus('idle')
      if (error.code === 'AUTH_RATE_LIMITED') {
        setErrorMessage('Too many attempts.')
        useResendWaits.setState({ limited: waitFor(error.retryAfterSeconds ?? ONE_MINUTE) })
      } else if (error.code === 'VALIDATION_FAILED') {
        setEmailError('Enter the email you registered with.')
      } else {
        setErrorMessage(MESSAGES[error.code] ?? "Can't reach RoomScanner. Try again.")
      }
    }
  }

  return { send, status, errorMessage, emailError, wait: longest(firstWait, limited, sent) }
}
