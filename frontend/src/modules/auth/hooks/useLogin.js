import { useState } from 'react'
import { useAuthStore } from '../../../shared/state/authStore'
import { authService } from '../services/authService'
import { waitFor } from './useSecondsLeft'

// Hook layer (FE-L03): calls the service, writes the session to Shared state,
// and gives the UI only what it needs to render (#44 §4).

const MESSAGES = {
  INVALID_CREDENTIALS: 'Email/phone or password is incorrect.',
  ACCOUNT_NOT_ACTIVATED: 'Your account is not activated. Check your email for the activation link.',
  AUTH_DEPENDENCY_UNAVAILABLE: "Can't sign in right now. Try again in a moment.",
}
const WAIT_MESSAGES = {
  ACCOUNT_LOCKED: 'Too many failed attempts.',
  LOGIN_RATE_LIMITED: 'Too many sign-in attempts.',
}

// Only digits (spaces are ignored) = a phone number, which needs a calling code.
export const isPhoneNumber = (identifier) => /^\d+$/.test(identifier.replace(/\s/g, ''))

export function useLogin() {
  const setSession = useAuthStore((state) => state.setSession)
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [errorMessage, setErrorMessage] = useState(null)
  const [callingCodeError, setCallingCodeError] = useState(null)
  const [lockout, setLockout] = useState(null) // { message, from, until } · times in ms; until is null when not given
  // 403 ACCOUNT_NOT_ACTIVATED: offer a new link. null, or the address that was sent ('' for a phone number).
  // Taken from the submitted sign-in, not from the field: typing in the field afterwards does not change it.
  const [activationEmail, setActivationEmail] = useState(null)

  const login = async ({ identifier, callingCode, password }) => {
    setIsSubmitting(true)
    setErrorMessage(null)
    setCallingCodeError(null)
    setLockout(null)
    const isPhone = isPhoneNumber(identifier)
    try {
      const session = await authService.login({
        identifier: isPhone ? identifier.replace(/\s/g, '') : identifier.trim(),
        callingCode: isPhone ? callingCode : null,
        password,
      })
      setSession(session)
      return session // truthy; the form reads the role from it (an admin goes to /admin, #134)
    } catch (error) {
      // Kept during the next sign-in, so the form (and its message) does not disappear while it is sent.
      setActivationEmail(error.code === 'ACCOUNT_NOT_ACTIVATED' ? (identifier.includes('@') ? identifier.trim() : '') : null)
      if (WAIT_MESSAGES[error.code]) {
        setLockout({ message: WAIT_MESSAGES[error.code], ...waitFor(error.retryAfterSeconds) })
      } else if (isPhone && error.details.some(({ field }) => field === 'phone')) {
        // The backend reports a phone login it can't read on `phone` (contract: Internal, POST /auth/login, 400):
        // no calling code, a code it doesn't know, or a number that isn't one.
        setCallingCodeError(callingCode ? 'Check the country code and phone number.' : 'Phone login needs country code.')
      } else {
        setErrorMessage(MESSAGES[error.code] ?? "Can't reach RoomScanner. Try again.")
      }
      return false
    } finally {
      setIsSubmitting(false)
    }
  }

  return { login, isSubmitting, errorMessage, callingCodeError, lockout, activationEmail }
}
