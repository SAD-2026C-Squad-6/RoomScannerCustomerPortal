import { useEffect, useRef, useState } from 'react'
import { useLocation } from 'react-router-dom'
import { forgetSsoQuery, initialSsoQuery } from '../../../shared/http/ssoArrival'
import { useAuthStore, useSession } from '../../../shared/state/authStore'
import { authService } from '../services/authService'
import { signOut } from '../services/signOut'
import { formErrors, PHONE_TAKEN, serverErrors } from '../utils/accountRules'

// Hook layer (FE-L03): the page Google sign-in comes back to (#41, #44 §4.4).
// The backend sends ?ticket=…&next=LOGIN|REGISTER or ?error=…. The ticket works once: it is read into memory, taken
// out of the address bar at once, never stored and never sent twice.

// What each answer shows: the message, and which button goes with it.
const RESULTS = {
  AUTH_RATE_LIMITED: { message: 'Too many attempts. Wait a minute before starting Google sign-in again.', action: 'login' },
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

export function useSsoResult() {
  const { pathname, search } = useLocation()
  const [query] = useState(() => readSsoQuery(search || initialSsoQuery()))
  const { isSignedIn } = useSession()
  const restoring = useAuthStore((state) => state.restoring)
  const isRestoring = restoring === 'pending'
  const setSession = useAuthStore((state) => state.setSession)
  const [result, setResult] = useState(query.result ?? null)
  const [isDone, setIsDone] = useState(false)
  const [errors, setErrors] = useState({})
  const [isSubmitting, setIsSubmitting] = useState(false)
  const ticketSent = useRef(false)

  useEffect(() => {
    forgetSsoQuery()
    if (search) window.history.replaceState(window.history.state, '', pathname)
  }, [pathname, search])

  const finish = (session) => {
    setIsDone(true)
    setSession(session)
  }

  const canSignIn = query.next === 'LOGIN' && restoring === 'done' && !isSignedIn && !isDone && !result
  useEffect(() => {
    if (!canSignIn || ticketSent.current) return
    ticketSent.current = true
    authService.ssoSession(query.ticket).then(finish, (error) => setResult(RESULTS[error.code] ?? RESULTS.START_AGAIN))
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [canSignIn])

  const register = async (form) => {
    const problems = formErrors(form, ['phone', 'countryOfResidence', 'birthday'])
    setErrors(problems)
    if (Object.keys(problems).length) return
    setIsSubmitting(true)
    try {
      finish(await authService.ssoRegister({ ticket: query.ticket, ...form }))
    } catch (error) {
      // These two are found before the ticket is used: correct the form and send the same ticket again.
      if (error.code === 'VALIDATION_FAILED') setErrors(serverErrors(error.details))
      else if (error.code === 'DUPLICATE_PHONE' && error.details.some(({ issue }) => issue === 'already_registered')) {
        setErrors({ phone: PHONE_TAKEN })
      } else if (error.code === 'DUPLICATE_PHONE') {
        setResult({ message: `${PHONE_TAKEN} Start Google sign-in again.`, action: 'google' })
      } else setResult(RESULTS[error.code] ?? RESULTS.START_AGAIN)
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

  return { view, result, errors, isSubmitting, register, switchAccount: signOut }
}
