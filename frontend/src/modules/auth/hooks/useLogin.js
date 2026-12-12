import { useState } from 'react'
import { useAuthStore } from '../../../shared/state/authStore'
import { authService } from '../services/authService'

// Hook layer (FE-L03): calls the service, writes the session to Shared state,
// and gives the UI only what it needs to render.

// The lock time comes from the server (Retry-After); it is not fixed here. The countdown is built in #44.
function lockedMessage(retryAfterSeconds) {
  if (retryAfterSeconds == null) return 'Too many failed attempts. Please try again later.'
  const minutes = Math.floor(retryAfterSeconds / 60)
  const seconds = String(retryAfterSeconds % 60).padStart(2, '0')
  return `Too many failed attempts. Try again in ${minutes}:${seconds}.`
}

export function useLogin() {
  const setSession = useAuthStore((state) => state.setSession)
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [errorMessage, setErrorMessage] = useState(null)
  const [retryAfterSeconds, setRetryAfterSeconds] = useState(null)

  const login = async (credentials) => {
    setIsSubmitting(true)
    setErrorMessage(null)
    setRetryAfterSeconds(null)
    try {
      const session = await authService.login(credentials)
      setSession(session)
      return true
    } catch (error) {
      if (error.status === 423) {
        setRetryAfterSeconds(error.retryAfterSeconds)
        setErrorMessage(lockedMessage(error.retryAfterSeconds))
      } else {
        setErrorMessage(error.message)
      }
      return false
    } finally {
      setIsSubmitting(false)
    }
  }

  return { login, isSubmitting, errorMessage, retryAfterSeconds }
}
