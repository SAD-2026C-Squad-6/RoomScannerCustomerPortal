import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { authService } from '../services/authService'
import { waitFor } from './useSecondsLeft'

// Hook layer (FE-L03): the emailed link /activate?token=… The call is made only when the customer presses the button:
// an email scanner that opens the link must not use it up (it works once).
// status: 'ready' | 'working' | 'active' | 'invalid' | 'unknown'

export function useActivate() {
  const { pathname, search } = useLocation()
  const navigate = useNavigate()
  const [token] = useState(() => new URLSearchParams(search).get('token'))
  const [status, setStatus] = useState(token ? 'ready' : 'invalid')
  const [wait, setWait] = useState(null) // { from, until } after 429: the link was not used, press again later

  const activate = async () => {
    setStatus('working')
    setWait(null)
    try {
      await authService.activate(token)
      setStatus('active')
    } catch (error) {
      if (error.status === 429 && error.code === 'AUTH_RATE_LIMITED') {
        // Refused before the token was looked at (#82): it still works. Never sent again by itself.
        setWait(waitFor(error.retryAfterSeconds))
        setStatus('ready')
      } else {
        // Without a clear answer it may have worked, so never say that it failed.
        setStatus(error.status === 400 ? 'invalid' : 'unknown')
      }
    }
    navigate(pathname, { replace: true }) // takes the token out of the address bar; it stays in this page's state
  }

  return { status, activate, wait }
}
