import { useState } from 'react'
import { create } from 'zustand'
import { authService } from '../services/authService'
import { waitFor } from './useSecondsLeft'

// Hook layer (FE-L03): "Send the activation email again" (POST /auth/activation/resend, CP-REG-S03).
// The backend always answers 202, also for an email without a pending account, so the page never says who has one.
// It sends at most one email a minute per account, the first minute counted from the registration: during a wait the
// button is off, so a press can't look like it worked while nothing was sent.
//   email   the address in the form now: the wait after a 202 and the answer shown belong to that address

const ONE_MINUTE = 60
const MESSAGES = {
  AUTH_DEPENDENCY_UNAVAILABLE: "We can't send emails right now. Your last link still works. Try again later.",
}

// The waits live outside the form, for this tab: the pages take the form away and put it back (another sign-in,
// "Back to sign in" after registering), and a wait must not end because of that.
//   limited  after a 429: for this browser, whatever the address (the limit counts per source)
//   sent     after a 202, or after registering: per address
export const useResendWaits = create(() => ({ limited: null, sent: {} }))
export const resetResendWaits = () => useResendWaits.setState({ limited: null, sent: {} })

const addressKey = (email) => email.trim().toLowerCase()

/** The minute before another email can go to this address: after registering, and after each 202. */
export function startResendWait(email) {
  useResendWaits.setState((state) => ({ sent: { ...state.sent, [addressKey(email)]: waitFor(ONE_MINUTE) } }))
}

// The wait that ends last (each one is { from, until } or null).
function longest(...waits) {
  return waits.filter(Boolean).reduce((last, wait) => (!last || wait.until > last.until ? wait : last), null)
}

const NO_ANSWER = { address: null, status: 'idle', errorMessage: null, emailError: null }

export function useResendActivation({ email = '' } = {}) {
  // The last request and its answer, for the address it was sent to.
  const [answer, setAnswer] = useState(NO_ANSWER)
  const limited = useResendWaits((state) => state.limited)
  const sent = useResendWaits((state) => state.sent[addressKey(email)])

  const send = async (address) => {
    const key = addressKey(address)
    setAnswer({ ...NO_ANSWER, address: key, status: 'sending' })
    try {
      await authService.resendActivation(address.trim())
      startResendWait(address)
      setAnswer({ ...NO_ANSWER, address: key, status: 'sent' })
    } catch (error) {
      if (error.code === 'AUTH_RATE_LIMITED') {
        useResendWaits.setState({ limited: waitFor(error.retryAfterSeconds ?? ONE_MINUTE) })
        setAnswer({ ...NO_ANSWER, address: key, errorMessage: 'Too many attempts.' })
      } else if (error.code === 'VALIDATION_FAILED') {
        setAnswer({ ...NO_ANSWER, address: key, emailError: 'Enter the email you registered with.' })
      } else {
        setAnswer({ ...NO_ANSWER, address: key, errorMessage: MESSAGES[error.code] ?? "Can't reach RoomScanner. Try again." })
      }
    }
  }

  // Another address in the field: the answer for the old one is not shown under it. The 429 wait stays, tab-wide.
  const shown = answer.address === addressKey(email) ? answer : NO_ANSWER
  return {
    send,
    status: shown.status,
    isSending: answer.status === 'sending',
    errorMessage: shown.errorMessage,
    emailError: shown.emailError,
    wait: longest(limited, sent),
  }
}
