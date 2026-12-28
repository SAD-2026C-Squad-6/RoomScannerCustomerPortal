import { useEffect, useRef, useState } from 'react'
import { useLocation } from 'react-router-dom'
import { forgetSsoQuery, initialSsoQuery } from '../../../shared/http/ssoArrival'
import { useAuthStore, useSession } from '../../../shared/state/authStore'
import { exchangeSso, SsoBootstrapError } from '../services/exchangeSso'
import { useSecondsLeft, waitFor } from './useSecondsLeft'
import { signOut } from '../services/signOut'
import { formErrors, PHONE_TAKEN, serverErrors } from '../utils/accountRules'

// Hook layer (FE-L03): the page Google sign-in comes back to (#41, #44 §4.4).
// The backend sends ?ticket=…&next=LOGIN|REGISTER or ?error=…. The ticket works once: it is read into memory, taken
// out of the address bar at once, never persisted and never replayed automatically.

// What each answer shows: the message, and which button goes with it.
const RESULTS = {
  RESTART_CONFLICT: {
    message: 'You may already be signed in. Open RoomScanner to check your current account, or sign in with your existing password.',
    action: 'open',
  },
  RESTORE_UNKNOWN: { message: 'Your previous session could not be confirmed. Start Google sign-in again.', action: 'google' },
  START_AGAIN: { message: "Google sign-in didn't work. Start Google sign-in again.", action: 'google' },
  SSO_FAILED: { message: "Google sign-in didn't work or was cancelled.", action: 'google' },
  SSO_UNAVAILABLE: { message: 'Google sign-in is not available right now. Try again later.', action: null },
  SSO_ACCOUNT_CONFLICT: { message: 'This email already has a RoomScanner account. Sign in with your password.', action: 'login' },
  SSO_TICKET_INVALID: { message: 'Google sign-in has expired. Start again.', action: 'google' },
  SSO_NOT_REGISTERED: { message: "There's no account for this Google account yet.", action: 'google' },
  SSO_ALREADY_REGISTERED: { message: 'This Google account already has an account.', action: 'google' },
  SSO_ACCOUNT_UNAVAILABLE: { message: "This account can't sign in with Google.", action: 'login' },
}
const URL_ERRORS = ['SSO_FAILED', 'SSO_UNAVAILABLE', 'SSO_ACCOUNT_CONFLICT']

// Exactly ticket + next, or exactly error; anything missing, repeated, mixed or unknown is refused.
export function readSsoQuery(search) {
  const entries = [...new URLSearchParams(search)]
  const query = Object.fromEntries(entries)
  if (entries.length === 1 && URL_ERRORS.includes(query.error)) return { result: RESULTS[query.error] }
  const isTicket = entries.length === 2 && query.ticket && ['LOGIN', 'REGISTER'].includes(query.next)
  return isTicket ? { ticket: query.ticket, next: query.next } : { result: RESULTS.START_AGAIN }
}

function exchangeFailure(error) {
  if (error instanceof SsoBootstrapError) {
    return { message: 'Could not prepare sign-in. Check your connection and try again.', action: 'retry' }
  }
  if (error.status === 429 && error.code === 'AUTH_RATE_LIMITED') {
    return { message: 'Too many attempts. Try again later.', action: 'retry', wait: waitFor(error.retryAfterSeconds) }
  }
  return RESULTS[error.code] ?? RESULTS.START_AGAIN
}

export function useSsoResult() {
  const { pathname, search } = useLocation()
  const [query] = useState(() => readSsoQuery(search || initialSsoQuery()))
  const { isSignedIn } = useSession()
  const restoring = useAuthStore((state) => state.restoring)
  const isRestoring = restoring === 'pending'
  const restoreUnknown = useAuthStore((state) => state.restoreUnknown)
  const restarting = useAuthStore((state) => state.googleRestart)
  const [exchangeResult, setResult] = useState(query.result ?? null)
  // The same conflict can mean a live session blocked Google start, or an email was already taken.
  // Let the customer leave the callback explicitly. Neither case authorizes another POST here.
  let result = exchangeResult
  if (query.ticket && restoreUnknown) result = RESULTS.RESTORE_UNKNOWN
  else if (restarting && exchangeResult === RESULTS.SSO_ACCOUNT_CONFLICT) result = RESULTS.RESTART_CONFLICT
  const [isDone, setIsDone] = useState(false)
  const [errors, setErrors] = useState({})
  const [isSubmitting, setIsSubmitting] = useState(false)
  const ticketSent = useRef(false)
  const secondsLeft = useSecondsLeft(result?.wait)

  // A retry resumes LOGIN or reopens the existing REGISTER form. Expiry stays with the server.
  const retry = () => {
    if (result?.action !== 'retry' || secondsLeft > 0) return
    ticketSent.current = false
    setResult(null)
  }

  useEffect(() => {
    forgetSsoQuery()
    if (search) window.history.replaceState(window.history.state, '', pathname)
  }, [pathname, search])

  const canSignIn = query.next === 'LOGIN' && restoring === 'done' && !isSignedIn && !isDone && !result
  useEffect(() => {
    if (!canSignIn || ticketSent.current) return
    ticketSent.current = true
    exchangeSso(query.ticket).then(
      () => setIsDone(true),
      (error) => setResult(exchangeFailure(error)),
    )
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [canSignIn])

  const register = async (form) => {
    if (useAuthStore.getState().restoreUnknown) return
    const problems = formErrors(form, ['phone', 'countryOfResidence', 'birthday'])
    setErrors(problems)
    if (Object.keys(problems).length) return
    setIsSubmitting(true)
    try {
      await exchangeSso(query.ticket, form)
      setIsDone(true)
    } catch (error) {
      // These two are found before the ticket is used: correct the form and send the same ticket again.
      if (error.code === 'VALIDATION_FAILED') setErrors(serverErrors(error.details))
      else if (error.code === 'DUPLICATE_PHONE' && error.details.some(({ issue }) => issue === 'already_registered')) {
        setErrors({ phone: PHONE_TAKEN })
      } else if (error.code === 'DUPLICATE_PHONE') {
        setResult({ message: `${PHONE_TAKEN} Start Google sign-in again.`, action: 'google' })
      } else setResult(exchangeFailure(error))
    } finally {
      setIsSubmitting(false)
    }
  }

  let view = 'working'
  if (isDone) view = 'done'
  else if (result) view = 'result'
  else if (isRestoring) view = 'working'
  else if (restoring === 'failed') view = 'restoreFailed'
  else if (isSignedIn) view = 'switch' // never replace a session without asking
  else if (query.next === 'REGISTER') view = 'register'

  return { view, result, errors, isSubmitting, register, switchAccount: signOut, retry, secondsLeft }
}
