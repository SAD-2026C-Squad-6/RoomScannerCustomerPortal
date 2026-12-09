import { useState } from 'react'
import { useAuthStore } from '../../../shared/state/authStore'
import { authService } from '../services/authService'

// Hook layer (FE-L03): calls the service, writes the session to Shared state,
// and gives the UI only what it needs to render.

const MESSAGES = {
  ACCOUNT_LOCKED: 'Too many failed attempts. Please wait a minute and try again.',
}

export function useLogin() {
  const setSession = useAuthStore((state) => state.setSession)
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [errorMessage, setErrorMessage] = useState(null)

  const login = async (credentials) => {
    setIsSubmitting(true)
    setErrorMessage(null)
    try {
      const session = await authService.login(credentials)
      setSession(session)
      return true
    } catch (error) {
      setErrorMessage(error.status === 423 ? MESSAGES.ACCOUNT_LOCKED : error.message)
      return false
    } finally {
      setIsSubmitting(false)
    }
  }

  return { login, isSubmitting, errorMessage }
}
